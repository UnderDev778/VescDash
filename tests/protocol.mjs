import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import ts from "typescript";
const code = ts.transpile(readFileSync("src/ble.ts", "utf8"), {
  target: ts.ScriptTarget.ES2020,
  module: ts.ModuleKind.ESNext,
});
globalThis.window = globalThis;
const { request, Decoder, Link } = await import(
  "data:text/javascript;base64," + Buffer.from(code).toString("base64")
);
const bytes = (s) => Buffer.from(s.replace(/\s/g, ""), "hex");
// Published packets: github.com/CamiAlfa/M365-BLE-PROTOCOL/blob/master/protocolo
const drive = bytes(
  "55aa 22 2301 b0 0000 0000 0000 0000 3d00 0000 5046 8a08 0000 0500 7c02 1801 0000 0000 0000 0000 08fd",
);
const pack = bytes("55aa 0c 2501 31 361e 6300 0100 0910 3131 69fe");
for (const [key, hex] of Object.entries({
  drive: "55aa032001b0200bff",
  pack: "55aa032201310a9eff",
  alternate: "55aa032201300c9dff",
}))
  assert.deepEqual(Buffer.from(request(key)), bytes(hex));
for (let i = 1; i < drive.length; i++) {
  const d = new Decoder();
  assert.equal(d.push("drive", drive.slice(0, i)), undefined);
  assert.deepEqual(d.push("drive", drive.slice(i)), {
    soc: 61,
    speed: 0,
    odo: 2.186,
    esc: 28,
  });
}
const bad = Buffer.from(pack);
bad[9] ^= 1;
const d = new Decoder();
assert.equal(d.push("pack", bad), undefined);
assert.equal(d.push("pack", drive), undefined);
assert.deepEqual(d.push("pack", pack), {
  soc: 99,
  voltage: 41.05,
  current: 0.01,
  capacity: 7.734,
  bms: 29,
  bms2: 29,
});
assert.deepEqual(d.push("range", bytes("55aa04230125260785ff")), {
  range: 18.3,
});
let running = true;
const link = new Link(
  () => {},
  (s) => {
    if (s?.voltage === 41.05) running = false;
  },
);
const log = [];
await link.poll(
  () => running,
  async (id) => {
    log.push(id);
    if (id === "drive") link.rx(drive);
    if (id === "alternate")
      link.rx(bytes("55aa 0e 2501 30 0000 361e 6300 0100 0910 3131 68fe"));
    if (log.length > 8) throw Error("Battery fallback failed");
  },
);
assert.deepEqual(log, ["drive", "pack", "body", "drive", "alternate"]);
console.log(
  "Packet decoding, resync, checksums, fragmentation and BMS fallback passed",
);
