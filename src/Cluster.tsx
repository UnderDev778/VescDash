import { memo } from "react";
export type Sample = {
  speed: number;
  soc: number;
  current: number;
  voltage: number;
  power: number;
  esc: number;
  body: number;
  bms2: number;
  capacity: number;
  duty: number;
  throttle: number;
  cons: number;
  avg: number;
  range: number;
  odo: number;
  trip: number;
  time: number;
  bms: number;
};
export const fmt = (n: number, p = 0) =>
  Number.isFinite(n) ? Number(n.toFixed(p)).toString() : "--";
export function Gear() {
  return (
    <svg viewBox="0 0 48 48" width="100%" height="100%">
      <g fill="currentColor">
        {Array.from({ length: 8 }, (_, i) => (
          <path
            key={i}
            transform={`rotate(${45 * i} 24 24)`}
            d="M18 10L20 2H28L30 10Z"
          />
        ))}
        <circle
          cx="24"
          cy="24"
          r="13"
          fill="none"
          stroke="currentColor"
          strokeWidth="9"
        />
      </g>
    </svg>
  );
}
type DialProps = {
  x: number;
  y: number;
  r: number;
  name: string;
  unit: string;
  v: number;
  min?: number;
  max?: number;
  step?: number;
  sub?: number;
  start?: number;
  sweep?: number;
  color?: string;
  avg?: number;
  range?: number;
};
const blue = "#52b9eb";
function polar(a: number, r: number) {
  return [Math.cos((a * Math.PI) / 180) * r, Math.sin((a * Math.PI) / 180) * r];
}
const Scale = memo(function Scale({
  r,
  name,
  min,
  max,
  step,
  sub,
  start,
  sweep,
}: Required<
  Pick<
    DialProps,
    "r" | "name" | "min" | "max" | "step" | "sub" | "start" | "sweep"
  >
>) {
  const n = Math.round(((max - min) / step) * sub);
  return (
    <>
      {Array.from({ length: n + 1 }, (_, i) => {
        const a = start + (sweep * i) / n,
          major = i % sub === 0,
          [x, y] = polar(a, r * 0.665),
          val = min + (step * i) / sub;
        return (
          <g key={i}>
            <path
              d={`M${r * 0.94} 0h-${r * (major ? 0.097 : 0.067)}`}
              transform={`rotate(${a})`}
              stroke={major ? "#999" : "#808080"}
              strokeWidth={r * (major ? 0.019 : 0.014)}
            />
            {major && (
              <text
                x={x}
                y={y}
                fill="#999"
                fontSize={r * (name === "CURRENT" ? 0.107 : 0.118)}
              >
                {name === "POWER" ? fmt(val / 1000, 2) + "k" : fmt(val, 1)}
              </text>
            )}
          </g>
        );
      })}
    </>
  );
});
function Dial({
  x,
  y,
  r,
  name,
  unit,
  v,
  min = 0,
  max = 100,
  step = 10,
  sub = 5,
  start = 75,
  sweep = 225,
  color = blue,
  avg,
  range,
}: DialProps) {
  const battery = name === "BATTERY",
    temp = name === "TEMP",
    cons = name === "CONSUMP.",
    big = name === "SPEED",
    a =
      start +
      sweep *
        Math.min(
          1,
          Math.max(0, ((Number.isFinite(v) ? v : 0) - min) / (max - min)),
        ),
    n = ((max - min) / step) * sub;
  const text = (value: string, dy: number, size: number, dx = 0) => (
    <text x={r * dx} y={r * dy} fontSize={size * r}>
      {value}
    </text>
  );
  return (
    <g transform={`translate(${x} ${y})`}>
      <circle r={r + 4} fill="#252525" />
      <circle r={r} fill="url(#rim)" />
      <circle r={r * 0.97} fill="#303030" />
      <path
        d={`M${-r * 0.82} ${-r * 0.51} A${r * 0.967} ${r * 0.967} 0 0 1 ${r * 0.95} ${-r * 0.18} Q0 ${-r * 0.83} ${-r * 0.82} ${-r * 0.51}`}
        fill="url(#shine)"
      />
      {(battery || temp) &&
        Number.isFinite(v) &&
        Array.from(
          {
            length:
              Math.floor(
                (Math.min(max - min, Math.max(v - min, 0)) * n) / (max - min),
              ) + 1,
          },
          (_, i) => (
            <path
              key={i}
              transform={`rotate(${start + (sweep * i) / n})`}
              d={`M${r * 0.953} 0h-${r * 0.052}`}
              stroke={
                battery
                  ? "#24bc2a"
                  : i / n > 0.85
                    ? "#ec6241"
                    : i / n > 0.7
                      ? "orange"
                      : blue
              }
              strokeWidth={(r * Math.abs(sweep) * 0.018) / n}
              opacity=".70"
            />
          ),
        )}
      <Scale {...{ r, name, min, max, step, sub, start, sweep }} />
      {
        <g
          style={{
            transform: `rotate(${a}deg) scale(${r / 100})`,
            transition: "transform 95ms linear",
          }}
        >
          <path fill={color} d="M72 -1L95 -5V5L72 1Z" />
          <path
            fill={battery ? "#89ef65" : "#e0f1fd"}
            d="M72 -1L95 -5V0L72 1Z"
            opacity=".84"
          />
        </g>
      }
      {battery ? (
        <>
          {text(name, -0.23, 0.116)}
          {text(
            range === Infinity ? "∞" : fmt(range!, 1),
            0.005,
            range === Infinity ? 0.46 : 0.31,
          )}
          {text(fmt(v) + (Number.isFinite(v) ? "%" : ""), 0.325, 0.17)}
          {text(unit, -0.045, 0.095, 0.53)}
          {text("RANGE", 0.092, 0.095, 0.6)}
        </>
      ) : (
        <>
          {text(name, temp ? -0.4 : cons ? -0.26 : -0.24, 0.119)}
          {temp && text(unit, -0.25, 0.115)}
          {text(
            fmt(
              v,
              name === "VOLTAGE"
                ? 2
                : cons || big || name === "CURRENT"
                  ? 1
                  : 0,
            ),
            0.03,
            0.303,
          )}
          {text(temp ? "°C" : unit, cons ? 0.29 : 0.284, 0.119)}
          {cons && (
            <>
              {text(Number.isFinite(avg) ? avg!.toFixed(1) : "--", 0.55, 0.273)}
              {text("AVG", 0.8, 0.112)}
            </>
          )}
        </>
      )}
    </g>
  );
}
export const metrics = {
  current: ["CURRENT", "A", -60, 60, 12, "#f2cf46"],
  duty: ["DUTY", "%", -100, 100, 8, "#b284ff"],
  power: ["POWER", "W", -1000, 2000, 3, blue],
  speed: ["SPEED", "KM/H", 0, 80, 8, blue],
  soc: ["BATTERY", "KM", 0, 100, 10, "#18bb28"],
  esc: ["TEMP", "ESC", 0, 100, 10, blue],
  body: ["TEMP", "BODY", 0, 100, 10, blue],
  cons: ["CONSUMP.", "WH/KM", -50, 50, 10, blue],
  voltage: ["VOLTAGE", "V", 0, 60, 6, "#b284ff"],
  bms: ["TEMP", "BMS", 0, 100, 10, blue],
  bms2: ["TEMP", "BMS 2", 0, 100, 10, blue],
  trip: ["TRIP", "KM", 0, 50, 5, blue],
  range: ["RANGE", "KM", 0, 60, 6, "#18bb28"],
  avg: ["AVERAGE", "WH/KM", 0, 50, 5, blue],
  capacity: ["CHARGE", "AH", 0, 20, 5, blue],
} as const;
export type Metric = keyof typeof metrics;
export type Config = {
  key: Metric;
  min: number;
  max: number;
  color: string;
  hidden?: boolean;
};
export function config(key: Metric): Config {
  const [, , min, max, , color] = metrics[key];
  return { key, min, max, color };
}
const slots = [
  [161, 175, 126, 61, 224, 6],
  [509, 175, 126, 119, -224, 6],
  [335, 150, 133, 127, 286, 4],
  [265, 548, 231, 45, 270, 5],
  [512, 550, 127, 45, 270, 5],
  [161, 922, 126, 75, 225, 5],
  [509, 922, 126, 105, -225, 5],
  [335, 949, 133, 142, 256, 4],
];
export default function Cluster({
  s,
  miles,
  word,
  quick,
  dials,
  peak,
}: {
  s: Sample;
  miles: boolean;
  word: string;
  quick: (i: number) => void;
  dials: Config[];
  peak: number;
}) {
  function dial(i: number) {
    const { key, min, max, color, hidden } = dials[i];
    if (hidden) return null;
    const [x, y, r, start, sweep, sub] = slots[i];
    const [name, u, , , ticks] = metrics[key];
    const unit = miles ? u.replace("KM", "MI").replace("MI/H", "MPH") : u;
    return (
      <g
        role="button"
        aria-label={"Customize " + name + " " + unit}
        style={{ cursor: "pointer" }}
        onClick={() => quick(i)}
      >
        <Dial
          {...{
            x,
            y,
            r,
            start,
            sweep,
            sub,
            name,
            unit,
            min,
            max,
            color,
            step: (max - min) / ticks,
            v: s[key],
            avg: s.avg,
            range: s.range,
          }}
        />
      </g>
    );
  }
  return (
    <svg
      className="cluster"
      viewBox="0 0 670 1096"
      fill="#d3d3d3"
      textAnchor="middle"
      dominantBaseline="central"
      aria-label="RT Data gauges"
    >
      <defs>
        <linearGradient id="rim" x2=".8" y2="1">
          <stop stopColor="#565656" />
          <stop offset=".55" stopColor="#414141" />
          <stop offset="1" stopColor="#505050" />
        </linearGradient>
        <linearGradient id="shine" x2="0" y2="1">
          <stop stopColor="#3a3a3a" />
          <stop offset="1" stopColor="#424242" />
        </linearGradient>
      </defs>
      {dial(0)}
      {dial(1)}
      {dial(2)}
      {dial(3)}
      {dial(4)}
      {word === "VESC" ? (
        <g transform="translate(490 352) scale(.96)" fill="#858585">
          <path d="M0 13L5 3H10L14 12L20 0H27L16 24H12L7 13Z M29 5H35L41 17L47 5H67V9H51V12H65V15H51V17H67V21H46V15L43 21H38Z M70 5H86V9H72V11H84L87 14V18L84 21H68V17H82V15H70L67 12V8Z M91 5H104V9H93V17H104V21H91L88 18V8Z" />
        </g>
      ) : (
        <text x="539" y="362" fontSize="22" fontStyle="italic" fill="#888">
          {word}
        </text>
      )}
      <g
        role="button"
        aria-label="Gauge settings"
        tabIndex={0}
        onClick={() => quick(3)}
        onKeyDown={(e) => e.key === "Enter" && quick(3)}
        style={{ cursor: "pointer", color: "#aaa" }}
        transform="translate(88 726)"
      >
        <circle r="34" stroke="#484848" fill="#282828" strokeWidth="4" />
        <svg x="-19" y="-19" width="38" height="38">
          <Gear />
        </svg>
      </g>
      <path
        d="M454 743h46m76 0h46"
        stroke="#808080"
        strokeWidth="4"
        strokeLinecap="round"
      />
      <text x="538" y="722" fontSize="14" fill="#999">
        TOP SPEED
      </text>
      <text x="538" y="746" fontSize="24">
        {peak > 0 ? fmt(peak, 1) : "--"}
      </text>
      {dial(5)}
      {dial(6)}
      {dial(7)}
    </svg>
  );
}
