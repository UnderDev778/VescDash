import { useEffect, useRef, useState } from "react";
import Cluster, {
  config,
  fmt,
  Gear,
  type Config,
  type Metric,
  type Sample,
} from "./Cluster";
import { Link, idle, type Reading } from "./ble";

const names: Record<Metric, string> = {
  speed: "Speed",
  soc: "Battery",
  voltage: "Voltage",
  current: "Current",
  power: "Power",
  esc: "ESC frame",
  body: "Body",
  bms: "BMS",
  bms2: "BMS 2",
  cons: "Consumption",
  trip: "Trip",
  duty: "Duty",
  range: "Range",
  avg: "Average",
  capacity: "Charge",
};
const keys = Object.keys(names) as Metric[];
const layouts: Record<string, Metric[]> = {
  Classic: ["current", "voltage", "power", "speed", "soc", "esc", "body", "cons"],
  Battery: [
    "current",
    "capacity",
    "power",
    "voltage",
    "soc",
    "bms",
    "bms2",
    "range",
  ],
  Ride: ["trip", "range", "avg", "speed", "soc", "current", "voltage", "power"],
  Thermal: ["bms", "bms2", "body", "esc", "soc", "current", "voltage", "power"],
};
const slots = [
  "Top left",
  "Top right",
  "Top center",
  "Main",
  "Middle right",
  "Bottom left",
  "Bottom right",
  "Bottom center",
];
const pages = ["BMS", "ESC", "Gauges", "Trip"];
const empty = () =>
  ({
    ...Object.fromEntries(keys.map((k) => [k, NaN])),
    odo: NaN,
    throttle: NaN,
    time: 0,
    trip: 0,
    cells: [],
  }) as unknown as Sample & { cells: number[] };
const defaults = {
  miles: false,
  rate: 5,
  word: true,
  preset: "Classic",
  sets: Object.fromEntries(
    Object.entries(layouts).map(([name, list]) => [name, list.map(config)]),
  ) as Record<string, Config[]>,
};
const newRide = () => ({ trip: 0, energy: 0, seconds: 0, last: 0, peak: 0 });
function loadRide() {
  try {
    const saved = JSON.parse(localStorage.getItem("vescdash-ride") || "null");
    return { ...newRide(), ...saved, last: 0 };
  } catch {
    return newRide();
  }
}
function storeRide(ride: ReturnType<typeof newRide>) {
  try {
    localStorage.setItem("vescdash-ride", JSON.stringify(ride));
  } catch {}
}
function converted(s: Sample, k: number) {
  return {
    ...s,
    trip: s.trip * k,
    speed: s.speed * k,
    range: s.range * k,
    odo: s.odo * k,
    cons: s.cons / k,
    avg: s.avg / k,
  };
}
function clock(t: number) {
  return [Math.floor(t / 3600), Math.floor(t / 60) % 60, Math.floor(t) % 60]
    .map((n) => String(n).padStart(2, "0"))
    .join(":");
}
function Graph({ data, color }: { data: number[]; color: string }) {
  const points = data.filter(Number.isFinite),
    hi = Math.max(...points),
    lo = Math.min(...points),
    span = hi - lo || 1;
  const d = data
    .map((n, i) =>
      Number.isFinite(n)
        ? `${Number.isFinite(data[i - 1]) ? "L" : "M"}${10 + (i * 340) / Math.max(1, data.length - 1)} ${hi === lo ? 40 : 70 - ((n - lo) * 60) / span}`
        : "",
    )
    .join(" ");
  return (
    <svg viewBox="0 0 360 80" preserveAspectRatio="none">
      <path
        stroke="#434343"
        strokeWidth=".7"
        d="M0 20H360M0 40H360M0 60H360M60 0V80M120 0V80M180 0V80M240 0V80M300 0V80"
      />
      {points.length > 1 ? (
        <>
          <path d={d} fill="none" strokeWidth="2" stroke={color} />
          <text x="5" y="12" fill="#bbb" fontSize="10">
            {fmt(hi, 2)}
          </text>
          {hi !== lo && (
            <text x="5" y="76" fill="#bbb" fontSize="10">
              {fmt(lo, 2)}
            </text>
          )}
        </>
      ) : (
        <text fill="#999" x="180" y="44" textAnchor="middle" fontSize="12">
          Waiting for data
        </text>
      )}
    </svg>
  );
}
export default function App() {
  const [tab, setTab] = useState(2),
    [page, setPage] = useState(2),
    [modal, setModal] = useState(""),
    [slot, setSlot] = useState(3),
    [status, setStatus] = useState(idle);
  const [prefs, save] = useState<typeof defaults>(() => {
    try {
      const saved = JSON.parse(localStorage.getItem("vescdash-v2") || "null");
      return saved
        ? { ...defaults, ...saved, sets: { ...defaults.sets, ...saved.sets } }
        : defaults;
    } catch {
      return defaults;
    }
  });
  const { miles, word, rate, preset, sets } = prefs,
    dials = sets[preset],
    dial = dials[slot],
    k = miles ? 0.621371 : 1,
    dist = miles ? "mi" : "km";
  const patch = (v: Partial<typeof prefs>) => save({ ...prefs, ...v });
  const change = (v: Partial<Config>) =>
    patch({
      sets: {
        ...sets,
        [preset]: dials.map((d, i) => (slot === i ? { ...d, ...v } : d)),
      },
    });
  const [saved] = useState(loadRide),
    start = () => ({ ...empty(), trip: saved.trip, time: saved.seconds }),
    [raw, setRaw] = useState(start),
    live = useRef(start()),
    history = useRef<Sample[]>([]),
    ride = useRef(saved),
    stored = useRef(0),
    touch = useRef([0, 0]);
  const [link] = useState(
    () =>
      new Link(setStatus, (reading: Reading | null) => {
        const r = ride.current;
        if (!reading) {
          r.last = 0;
          storeRide(r);
          history.current = [];
          live.current = { ...empty(), trip: r.trip, time: r.seconds };
          setRaw(live.current);
          return;
        }
        const s = { ...live.current, ...reading };
        s.power = s.voltage * s.current;
        s.cons = s.speed > 1 ? s.power / s.speed : NaN;
        if (reading.speed !== undefined) {
          const now = performance.now(),
            dt = r.last ? (now - r.last) / 1000 : 0;
          r.last = now;
          if (dt < 4) {
            r.trip += (s.speed * dt) / 3600;
            r.seconds += dt;
            if (Number.isFinite(s.power)) r.energy += (s.power * dt) / 3600;
          }
          r.peak = Math.max(r.peak, s.speed);
          s.trip = r.trip;
          s.time = r.seconds;
          if (now - stored.current > 5000) {
            stored.current = now;
            storeRide(r);
          }
          s.avg =
            r.trip > 0.01 && Number.isFinite(s.power) ? r.energy / r.trip : NaN;
          history.current = [...history.current.slice(-149), s];
        }
        live.current = s;
        setRaw(s);
      }),
  );
  useEffect(() => {
    link.rate = rate;
    try {
      localStorage.setItem("vescdash-v2", JSON.stringify(prefs));
    } catch {}
  }, [prefs, link, rate]);
  useEffect(() => () => link.stop(), [link]);
  useEffect(() => {
    const close = (e: KeyboardEvent) => {
      if (e.key === "Escape") setModal("");
    };
    window.addEventListener("keydown", close);
    return () => window.removeEventListener("keydown", close);
  }, []);
  useEffect(() => {
    // Android back button: true means the press was handled here.
    (window as any).nativeBack = () => {
      if (!modal && tab === 2 && page === 2) return false;
      if (modal) setModal("");
      else {
        setTab(2);
        setPage(2);
      }
      return true;
    };
  }, [modal, tab, page]);
  const s = converted(raw, k),
    connected = status.startsWith("Connected"),
    busy =
      connected ||
      /scanning|connecting|checking|subscribing|discovering/i.test(status);
  const scan = () => {
    if (busy || status.length > 45) setTab(0);
    else link.scan();
  };
  const reset = () => {
    ride.current = newRide();
    storeRide(ride.current);
    history.current = [];
    live.current = { ...live.current, trip: 0, time: 0, avg: NaN };
    setRaw(live.current);
  };
  const unit = (id: Metric) =>
    ({
      speed: miles ? "mph" : "km/h",
      soc: "%",
      current: "A",
      voltage: "V",
      power: "W",
      duty: "%",
      range: dist,
      trip: dist,
      cons: "Wh/" + dist,
      avg: "Wh/" + dist,
      capacity: "Ah",
      esc: "°C",
      body: "°C",
      bms: "°C",
      bms2: "°C",
    })[id];
  const row = (id: Metric) => (
    <label key={id}>
      {names[id]}
      <span>
        {id === "trip"
          ? s.trip.toFixed(2)
          : fmt(
              s[id],
              ["current", "voltage", "capacity"].includes(id) ? 2 : 1,
            )}{" "}
        {unit(id)}
      </span>
    </label>
  );
  const statusButton = (
    <button className="status" onClick={scan}>
      {status}
    </button>
  );
  const open = (i: number) => {
    setSlot(i);
    setModal("Gauges");
  };
  const presetRow = (
    <label>
      Dashboard
      <select
        value={preset}
        onChange={(e) => patch({ preset: e.target.value })}
      >
        {Object.keys(layouts).map((n) => (
          <option key={n}>{n}</option>
        ))}
      </select>
    </label>
  );
  const settings = (
    <>
      <label>
        Units
        <button onClick={() => patch({ miles: !miles })}>
          {unit("speed")}
        </button>
      </label>
      <label>
        Update target
        <select value={rate} onChange={(e) => patch({ rate: +e.target.value })}>
          {[1, 2, 5, 10].map((n) => (
            <option key={n} value={n}>
              {n} Hz
            </option>
          ))}
        </select>
      </label>
      <label>
        Wordmark
        <button onClick={() => patch({ word: !word })}>
          {word ? "VESC" : "Hidden"}
        </button>
      </label>
      {presetRow}
      <label>
        RT Data<button onClick={() => open(3)}>Customize</button>
      </label>
      <label>
        Trip<button onClick={reset}>Reset</button>
      </label>
    </>
  );
  const charts: Metric[] =
    page === 0
      ? ["voltage", "current", "bms", "bms2"]
      : ["speed", "power", "esc", "body"];
  return (
    <main>
      <nav>
        {["Start", "Dashboard", "RT Data"].map((name, i) => (
          <button
            key={name}
            className={tab === i ? "active" : ""}
            onClick={() => {
              setTab(i);
              if (i === 2) setPage(2);
            }}
          >
            {name}
          </button>
        ))}
      </nav>
      <section
        onTouchStart={(e) => {
          touch.current = [e.touches[0].clientX, e.touches[0].clientY];
        }}
        onTouchEnd={(e) => {
          const dx = e.changedTouches[0].clientX - touch.current[0],
            dy = e.changedTouches[0].clientY - touch.current[1];
          if (Math.abs(dx) > 50 && Math.abs(dx) > Math.abs(dy))
            setTab(Math.min(2, Math.max(0, tab - Math.sign(dx))));
          else if (tab === 2 && page === 2 && Math.abs(dy) > 60)
            setPage(page - Math.sign(dy));
        }}
      >
        {tab === 0 ? (
          <article>
            <h2>Xiaomi</h2>
            {statusButton}
            <div className="actions">
              <button disabled={busy} onClick={() => link.scan()}>
                Scan
              </button>
              <button onClick={() => link.stop()}>Stop / Disconnect</button>
            </div>
            {settings}
            <p>
              -- means unavailable. ESC frame and Body may report the same frame
              sensor. Duty requires a supported controller reading.
            </p>
          </article>
        ) : tab === 1 ? (
          <article>
            <h2>Dashboard</h2>
            {statusButton}
            {keys.filter((id) => id !== "duty").map(row)}
          </article>
        ) : (
          <>
            {page === 2 ? (
              <Cluster
                s={s}
                miles={miles}
                word={word ? "VESC" : ""}
                peak={ride.current.peak * k}
                quick={open}
                dials={dials}
              />
            ) : (
              <article key={page}>
                <h2>{pages[page]}</h2>
                {statusButton}
                {page === 3 ? (
                  <>
                    {(
                      ["trip", "speed", "cons", "avg", "range"] as Metric[]
                    ).map(row)}
                    <label>
                      Top speed
                      <span>
                        {fmt(ride.current.peak * k, 1)} {unit("speed")}
                      </span>
                    </label>
                    <label>
                      Up-time<span>{clock(s.time)}</span>
                    </label>
                    <label>
                      Trip<button onClick={reset}>Reset</button>
                    </label>
                  </>
                ) : (
                  <>
                    {charts.map((id, i) => (
                      <div key={id}>
                        {row(id)}
                        <Graph
                          data={history.current.map((h) => converted(h, k)[id])}
                          color={
                            ["#56bdeb", "#f2cf46", "#ed813f", "#b284ff"][i]
                          }
                        />
                      </div>
                    ))}
                    {page === 0 && (
                      <>
                        {row("capacity")}
                        {row("soc")}
                        <h2>Cell groups</h2>
                        {raw.cells.length ? (
                          raw.cells.map((v, i) => (
                            <label key={i}>
                              Cell {i + 1}
                              <span>
                                {Number.isFinite(v) ? v.toFixed(3) : "--"} V
                              </span>
                            </label>
                          ))
                        ) : (
                          <p>--</p>
                        )}
                      </>
                    )}
                  </>
                )}
              </article>
            )}
            <aside>
              {pages.map((name, i) => (
                <button
                  title={name}
                  key={name}
                  aria-label={name}
                  className={page === i ? "on" : ""}
                  onClick={() => setPage(i)}
                />
              ))}
            </aside>
          </>
        )}
      </section>
      <div className="lcd">
        <div>
          ODOMETER<b>{fmt(s.odo, 1)}</b>
        </div>
        <div>
          TRIP<b>{s.trip.toFixed(1)}</b>
        </div>
        <div>
          UP-TIME<b>{clock(s.time)}</b>
        </div>
      </div>
      <footer>
        <button aria-label="Settings" onClick={() => setModal("Settings")}>
          <Gear />
        </button>
        <button onClick={scan}>
          {status.length > 45
            ? busy
              ? "Connecting…"
              : "Scan unavailable — Details"
            : status}
        </button>
        <button onClick={() => setModal("CAN")}>
          CAN
          <svg viewBox="0 0 48 12">
            <path fill="currentColor" d="M0 5H32V1L47 6L32 11V7H0Z" />
          </svg>
        </button>
      </footer>
      {modal && (
        <div className="overlay" onClick={() => setModal("")}>
          <article
            role="dialog"
            aria-label={modal}
            onClick={(e) => e.stopPropagation()}
          >
            <h2>{modal}</h2>
            {modal === "Settings" ? (
              <>
                {settings}
                {!(window as any).AndroidBle && (
                  <div className="actions">
                    <a href="./VescDash.zip" download>Download VescDash source (.zip)</a>
                  </div>
                )}
              </>
            ) : modal === "CAN" ? (
              <p>CAN forwarding is unavailable over Xiaomi Bluetooth.</p>
            ) : (
              <>
                {presetRow}
                <label>
                  Position
                  <select
                    value={slot}
                    onChange={(e) => setSlot(+e.target.value)}
                  >
                    {slots.map((name, i) => (
                      <option key={i} value={i}>
                        {name}
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  Reading
                  <select
                    value={dial.key}
                    onChange={(e) =>
                      change({
                        ...config(e.target.value as Metric),
                        hidden: false,
                      })
                    }
                  >
                    {keys.map((id) => (
                      <option key={id} value={id}>
                        {names[id]}
                      </option>
                    ))}
                  </select>
                </label>
                {(["min", "max"] as const).map((field) => (
                  <label key={preset + slot + dial.key + field}>
                    {field === "min" ? "Minimum" : "Maximum"}
                    <input
                      type="number"
                      defaultValue={dial[field]}
                      onBlur={(e) => {
                        const n = e.target.valueAsNumber;
                        if (
                          Math.abs(n) <= 100000 &&
                          (field === "min" ? n < dial.max : n > dial.min)
                        )
                          change({ [field]: n });
                        else e.target.value = String(dial[field]);
                      }}
                    />
                  </label>
                ))}
                <label>
                  Needle
                  <input
                    type="color"
                    value={dial.color}
                    onChange={(e) => change({ color: e.target.value })}
                  />
                </label>
                <label>
                  Visible
                  <input
                    type="checkbox"
                    checked={!dial.hidden}
                    onChange={(e) => change({ hidden: !e.target.checked })}
                  />
                </label>
                <button
                  onClick={() => {
                    patch({
                      sets: { ...sets, [preset]: layouts[preset].map(config) },
                    });
                    setModal("");
                  }}
                >
                  Reset dashboard
                </button>
              </>
            )}
            <div className="flex justify-end">
              <button
                onClick={() => {
                  if (modal === "Gauges") {
                    setTab(2);
                    setPage(2);
                  }
                  setModal("");
                }}
              >
                Done
              </button>
            </div>
          </article>
        </div>
      )}
    </main>
  );
}
