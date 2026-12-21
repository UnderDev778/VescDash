import { useEffect, useRef, useState } from "react";
import Cluster, { Gear, fmt, type Sample } from "./Cluster";
const initial = {
  demo: true,
  miles: false,
  word: "VESC",
  custom: "M365",
  sensor: "Motor",
  duty: true,
  hz: 10,
};
const seed = { trip: 4.2, energy: 2.1, t: 0, km: 0, wh: 0 };
function read<T>(key: string, d: T): T {
  try {
    return { ...d, ...JSON.parse(localStorage.getItem(key) || "{}") };
  } catch {
    return d;
  }
}
function simulation(r: typeof seed, dt: number): Sample {
  r.t += dt;
  const t = r.t % 60,
    speed =
      t < 8
        ? 0
        : t < 17
          ? (t - 8) * 2.5
          : t < 28
            ? 22.5
            : t < 43
              ? 22.5 + 2 * Math.sin(((t - 28) * Math.PI * 2) / 15)
              : Math.max(0, 22.5 - (t - 43) * 2.5),
    current = !speed
      ? 0
      : t < 17
        ? 12
        : t < 43
          ? 5.4 + Math.sin(t * 1.8)
          : -4.2,
    voltage =
      32.7 + Math.max(0, 89 - (r.km * 10) / 2.8) * 0.08 - current * 0.13,
    power = voltage * current;
  r.km += (speed * dt) / 3600;
  r.wh += (power * dt) / 3600;
  r.trip += (speed * dt) / 3600;
  r.energy += (power * dt) / 3600;
  const heat = 6 * (1 - Math.cos((t * Math.PI) / 30)),
    avg = r.trip ? r.energy / r.trip : NaN;
  return {
    speed,
    current,
    power,
    voltage,
    soc: Math.max(0, 89 - (r.km * 10) / 2.8),
    esc: 17 + heat,
    motor: 18 + heat * 1.4,
    bms: 19 + heat * 0.25,
    duty: speed ? speed * 3.5 : 0,
    throttle: current > 0 ? current * 7 : 0,
    cons: speed >= 1 ? power / speed : 0,
    avg,
    range: speed ? NaN : Infinity,
    odo: 11.7 + r.km,
    trip: r.trip,
    time: 2495 + r.t,
  };
}
const empty = Object.fromEntries(
  Object.keys(simulation({ ...seed }, 0)).map((k) => [k, NaN]),
) as Sample;
const clock = (t: number) =>
  [Math.floor(t / 3600), Math.floor(t / 60) % 60, Math.floor(t) % 60]
    .map((x) => String(x).padStart(2, "0"))
    .join(":");
function Spark({ data }: { data: number[] }) {
  const low = Math.min(0, ...data),
    hi = Math.max(1, ...data);
  return (
    <svg viewBox="0 0 240 54">
      <polyline
        fill="none"
        stroke="#55b5ed"
        strokeWidth="2"
        points={data
          .map(
            (v, i) =>
              `${240 - 2 * (data.length - 1 - i)},${51 - (48 * (v - low)) / (hi - low)}`,
          )
          .join(" ")}
      />
    </svg>
  );
}
export default function App() {
  const [cfg, set] = useState(() => read("settings", initial)),
    [tab, go] = useState(2),
    [page, show] = useState(2),
    [quick, open] = useState(false),
    [paused, pause] = useState(false),
    [reset, ask] = useState(false);
  const ride = useRef(read("ride", seed)),
    x = useRef(0),
    history = useRef<Sample[]>([]);
  const [data, update] = useState(() => simulation(ride.current, 0)),
    s = cfg.demo ? data : empty,
    k = cfg.miles ? 0.621371 : 1,
    unit = cfg.miles ? "mi" : "km";
  function change(p: Partial<typeof cfg>) {
    set({ ...cfg, ...p });
  }
  useEffect(() => {
    localStorage.setItem("settings", JSON.stringify(cfg));
    let last = performance.now();
    const save = () =>
      localStorage.setItem("ride", JSON.stringify(ride.current));
    const id = setInterval(() => {
      const now = performance.now(),
        dt = (now - last) / 1000;
      last = now;
      if (document.hidden || !cfg.demo || paused || dt > 1) return;
      const next = simulation(ride.current, dt);
      history.current = [...history.current.slice(-119), next];
      update(next);
    }, 1000 / cfg.hz);
    const checkpoint = setInterval(save, 5000);
    window.addEventListener("pagehide", save);
    return () => {
      save();
      clearInterval(id);
      clearInterval(checkpoint);
      window.removeEventListener("pagehide", save);
    };
  }, [cfg, paused]);
  const settings = (
    <>
      <label>
        Speed & distance
        <select
          value={unit}
          onChange={(e) => change({ miles: e.target.value === "mi" })}
        >
          <option value="km">km/h</option>
          <option value="mi">mph</option>
        </select>
      </label>
      <label>
        Temperature source
        <select
          value={cfg.sensor}
          onChange={(e) => change({ sensor: e.target.value })}
        >
          <option>Motor</option>
          <option>BMS</option>
          <option>Disabled</option>
        </select>
      </label>
      <label>
        Duty display
        <input
          type="checkbox"
          checked={cfg.duty}
          onChange={() => change({ duty: !cfg.duty })}
        />
      </label>
      <label>
        Update rate
        <select
          value={cfg.hz}
          onChange={(e) => change({ hz: +e.target.value })}
        >
          <option value={5}>5 Hz</option>
          <option value={10}>10 Hz</option>
        </select>
      </label>
      <label>
        Wordmark
        <select
          value={cfg.word}
          onChange={(e) => change({ word: e.target.value })}
        >
          <option>VESC</option>
          <option>Custom</option>
          <option>Hidden</option>
        </select>
      </label>
      {cfg.word === "Custom" && (
        <label>
          Label
          <input
            value={cfg.custom}
            maxLength={10}
            onChange={(e) => change({ custom: e.target.value })}
          />
        </label>
      )}
    </>
  );
  const metrics: [string, number, string, (keyof Sample)?][] = [
    ["Speed", s.speed * k, unit === "mi" ? "mph" : "km/h", "speed"],
    ["Battery", s.soc, "%"],
    ["Voltage", s.voltage, "V"],
    ["Current", s.current, "A", "current"],
    ["Power", s.power, "W", "power"],
    ["ESC", s.esc, "°C", "esc"],
    [
      cfg.sensor,
      cfg.sensor === "Motor" ? s.motor : cfg.sensor === "BMS" ? s.bms : NaN,
      "°C",
    ],
    ["Consumption", s.cons / k, "Wh/" + unit],
    ["Trip", s.trip * k, unit],
    ["Duty", cfg.duty ? s.duty : NaN, "%"],
    ["Throttle", s.throttle, "%"],
    ["BMS", s.bms, "°C"],
  ];
  const status = cfg.demo
    ? paused
      ? "Demo paused"
      : "Demo mode"
    : "Disconnected — Tap to scan";
  return (
    <main>
      <nav>
        {["Start", "Dashboard", "RT Data"].map((t, i) => (
          <button
            key={t}
            className={tab === i ? "active" : ""}
            onClick={() => {
              go(i);
              if (i === 2) show(2);
            }}
          >
            {t}
          </button>
        ))}
      </nav>
      <section
        onTouchStart={(e) => (x.current = e.touches[0].clientX)}
        onTouchEnd={(e) => {
          const d = x.current - e.changedTouches[0].clientX;
          if (tab === 2 && Math.abs(d) > 45)
            show(Math.min(3, Math.max(0, page + Math.sign(d))));
        }}
      >
        {tab === 0 ? (
          <article>
            <h2>Xiaomi M365</h2>
            <p>
              BLE scanning is available in the Android app. This preview runs
              the simulator.
            </p>
            <div className="actions">
              <a href="./app-debug.apk" download>
                Download APK
              </a>
              <a href="./M365.zip" download>
                Android source
              </a>
            </div>
            <label>
              Demo mode
              <input
                type="checkbox"
                checked={cfg.demo}
                onChange={() => change({ demo: !cfg.demo })}
              />
            </label>
            {cfg.demo && (
              <div className="actions">
                <button onClick={() => pause(!paused)}>
                  {paused ? "Start" : "Pause"}
                </button>
                <button
                  onClick={() => {
                    ride.current = { ...seed };
                    history.current = [];
                    update(simulation(ride.current, 0));
                    pause(false);
                  }}
                >
                  Restart demo
                </button>
              </div>
            )}
            <h2>Gauge settings</h2>
            {settings}
            <p>
              Motor temperature, duty and throttle are simulated only. Missing
              readings appear as --.
            </p>
            {cfg.demo &&
              (reset ? (
                <div className="actions">
                  <button
                    onClick={() => {
                      ride.current.trip = ride.current.energy = 0;
                      update(simulation(ride.current, 0));
                      ask(false);
                    }}
                  >
                    Confirm reset
                  </button>
                  <button onClick={() => ask(false)}>Cancel</button>
                </div>
              ) : (
                <button onClick={() => ask(true)}>Reset trip</button>
              ))}
          </article>
        ) : tab === 2 && page === 2 ? (
          <Cluster
            s={s}
            miles={cfg.miles}
            word={
              cfg.word === "Hidden"
                ? ""
                : cfg.word === "Custom"
                  ? cfg.custom
                  : cfg.word
            }
            quick={() => open(true)}
            sensor={cfg.sensor}
            duty={cfg.duty}
          />
        ) : (
          <article key={`${tab}${page}`}>
            <h2>
              {tab === 1
                ? "Dashboard"
                : ["Overview", "Telemetry", "", "ESC / BMS"][page]}
            </h2>
            {(tab === 1
              ? metrics.slice(0, 9)
              : page === 0
                ? metrics.slice(0, 5)
                : page === 3
                  ? metrics.filter((_, i) =>
                      [1, 2, 3, 5, 9, 10, 11].includes(i),
                    )
                  : metrics
            ).map(([name, value, u, key], i) => (
              <div key={i}>
                <label>
                  {name}
                  <strong>
                    {fmt(value, 1)} {u}
                  </strong>
                </label>
                {tab === 1 && key && cfg.demo && (
                  <Spark data={history.current.map((h) => h[key])} />
                )}
              </div>
            ))}
            <p>{status}</p>
          </article>
        )}
        {tab === 2 && (
          <aside>
            {[0, 1, 2, 3].map((i) => (
              <button
                aria-label={"Page " + (i + 1)}
                key={i}
                className={page === i ? "on" : ""}
                onClick={() => show(i)}
              />
            ))}
          </aside>
        )}
      </section>
      <div className="lcd">
        {["ODOMETER", "TRIP", "UP-TIME"].map((l, i) => (
          <div key={l}>
            {l}
            <b>
              {!cfg.demo
                ? "--"
                : [
                    (s.odo * k).toFixed(1),
                    (s.trip * k).toFixed(1),
                    clock(s.time),
                  ][i]}
            </b>
          </div>
        ))}
      </div>
      <footer>
        <button aria-label="Settings" onClick={() => go(0)}>
          <Gear />
        </button>
        <button onClick={() => go(0)}>{status}</button>
        <button
          aria-label="CAN views"
          onClick={() => {
            go(2);
            show((page + 1) % 4);
          }}
        >
          CAN
          <svg viewBox="0 0 50 12">
            <path fill="currentColor" d="M2 5H32V0L48 6L32 12V7H2Z" />
          </svg>
        </button>
      </footer>
      {quick && (
        <div className="overlay" onClick={() => open(false)}>
          <article onClick={(e) => e.stopPropagation()}>
            <h2>Gauge settings</h2>
            {settings}
            <button onClick={() => open(false)}>Done</button>
          </article>
        </div>
      )}
    </main>
  );
}
