import type { Sample } from "./Cluster";
export const blocks = {
  drive: [32, 176, 32],
  pack: [34, 49, 10],
  alternate: [34, 48, 12],
  body: [32, 62, 2],
  range: [32, 37, 2],
  cells: [34, 64, 20],
} as const;
type Block = keyof typeof blocks;
export type Reading = Partial<Sample> & { cells?: number[] };
const check = (a: number[]) => a.reduce((x, y) => x + y, 0) ^ 65535;
export function request(id: Block) {
  const [target, start, len] = blocks[id],
    a = [3, target, 1, start, len],
    c = check(a);
  return new Uint8Array([85, 170, ...a, c & 255, c >> 8]);
}
const valid = (v: number, l: number, h: number) => (v >= l && v <= h ? v : NaN);
export class Decoder {
  buf: number[] = [];
  push(id: Block, data: Uint8Array): Reading | undefined {
    const [target, start, len] = blocks[id],
      header = [85, 170, len + 2, target + 3, 1, start],
      q = this.buf;
    q.push(...data);
    while (q.length) {
      if (header.some((v, i) => i < q.length && q[i] !== v)) {
        q.shift();
        continue;
      }
      if (q.length < len + 8) return;
      if (check(q.slice(2, len + 6)) !== q[len + 6] + 256 * q[len + 7]) {
        q.shift();
        continue;
      }
      const v = new DataView(
          Uint8Array.from(q.splice(0, len + 8)).buffer,
          6,
          len,
        ),
        offset = (word: number) => (word - start) * 2,
        u = (word: number) => v.getUint16(offset(word), true),
        signed = (word: number) => v.getInt16(offset(word), true);
      switch (id) {
        case "drive":
          return {
            speed: valid(u(181), 0, 65534) / 1000,
            soc: valid(u(180), 0, 100),
            esc: valid(signed(187) / 10, -40, 150),
            odo: valid(v.getUint32(14, true), 0, 4294967294) / 1000,
          };
        case "body":
          return { body: valid(signed(start) / 10, -40, 150) };
        case "range":
          return { range: valid(u(start), 0, 60000) / 100 };
        case "cells":
          return {
            cells: Array.from(
              { length: 10 },
              (_, i) => valid(u(start + i), 1500, 4800) / 1000,
            ),
          };
        default:
          return {
            capacity: valid(u(49), 0, 65000) / 1000,
            soc: valid(u(50), 0, 100),
            current: valid(signed(51) / 100, -150, 150),
            voltage: valid(u(52) / 100, 15, 90),
            bms: valid((u(53) & 255) - 20, -20, 110),
            bms2: valid((u(53) >> 8) - 20, -20, 110),
          };
      }
    }
  }
}
const uuid = (n: number) => `6e40000${n}-b5a3-f393-e0a9-e50e24dcca9e`;
export const idle = "Disconnected — Tap to scan";
const bridge = (window as any).AndroidBle;
const pause = (ms: number) => new Promise((r) => setTimeout(r, ms));
export class Link {
  rate = 5;
  epoch = 0;
  device: any;
  notify: any;
  rx = (_: Uint8Array) => {};
  ack = (_: boolean) => {};
  constructor(
    public status: (s: string) => void,
    public update: (s: Reading | null) => void,
  ) {}
  stop(message = idle) {
    this.epoch++;
    this.ack(false);
    this.rx = () => {};
    bridge?.stop();
    this.notify?.removeEventListener(
      "characteristicvaluechanged",
      this.onValue,
    );
    this.device?.gatt?.disconnect();
    this.device = null;
    this.update(null);
    this.status(message);
  }
  onValue = (e: any) => {
    const v = e.target.value;
    this.rx(new Uint8Array(v.buffer, v.byteOffset, v.byteLength));
  };
  async scan() {
    this.stop();
    const token = this.epoch,
      active = () => token === this.epoch;
    const fail = (e: any) => {
      if (active())
        this.stop(
          e.name === "NotFoundError"
            ? idle
            : e.name === "SecurityError"
              ? "Bluetooth blocked — open in Chrome over HTTPS"
              : e.message || "Connection failed",
        );
    };
    this.status("Scanning for devices…");
    if (bridge) {
      (window as any).nativeEvent = (kind: string, value: string) => {
        if (!active()) return;
        if (kind === "error") this.stop(value);
        if (kind === "status") this.status(value);
        if (kind === "data")
          this.rx(Uint8Array.from(atob(value), (c) => c.charCodeAt(0)));
        if (kind === "sent") this.ack(true);
        if (kind === "ready")
          this.poll(
            active,
            (id) =>
              new Promise<void>((resolve, reject) => {
                this.ack = (ok) =>
                  ok ? resolve() : reject(Error("Write failed"));
                bridge.read(id);
              }),
          ).catch(fail);
      };
      bridge.scan();
      return;
    }
    const bt = (navigator as any).bluetooth;
    if (!bt)
      return this.stop(
        "Bluetooth unavailable — use Chrome over HTTPS or the Android app",
      );
    try {
      const device = await bt.requestDevice({
        acceptAllDevices: true,
        optionalServices: [uuid(1)],
      });
      if (!active()) return;
      this.device = device;
      this.status("Connecting…");
      device.addEventListener(
        "gattserverdisconnected",
        () => {
          if (active()) this.stop("Connection lost — Tap to scan");
        },
        { once: true },
      );
      const server = await device.gatt.connect();
      if (!active()) {
        server.disconnect();
        return;
      }
      const svc = await server.getPrimaryService(uuid(1)),
        tx = await svc.getCharacteristic(uuid(3)),
        input = await svc.getCharacteristic(uuid(2));
      if (!active()) return;
      this.notify = tx;
      tx.addEventListener("characteristicvaluechanged", this.onValue);
      await tx.startNotifications();
      await this.poll(active, (id) =>
        input.properties.writeWithoutResponse
          ? input.writeValueWithoutResponse(request(id))
          : input.writeValueWithResponse(request(id)),
      );
    } catch (e) {
      fail(e);
    }
  }
  async poll(active: () => boolean, write: (id: Block) => Promise<void>) {
    if (!active()) return;
    this.status("Checking telemetry…");
    await pause(180);
    const read = async (id: Block) => {
      if (!active()) return;
      const decoder = new Decoder();
      let timer = 0,
        watch = 0;
      const reply = new Promise<Reading | undefined>((resolve) => {
        this.rx = (data) => {
          const result = decoder.push(id, data);
          if (result) resolve(result);
        };
        timer = window.setTimeout(resolve, id === "drive" ? 1100 : 550);
      });
      try {
        await Promise.race([
          write(id),
          new Promise((_, reject) => {
            watch = window.setTimeout(
              () => reject(Error("Bluetooth write timeout")),
              2500,
            );
          }),
        ]);
        return await reply;
      } finally {
        clearTimeout(timer);
        clearTimeout(watch);
        if (active()) this.rx = () => {};
      }
    };
    let packSocUntil = 0,
      misses = 0,
      count = 0,
      pack: Block = "pack",
      retry = 0,
      connected = false;
    const extras: Block[] = ["body", "range", "cells"];
    let next = 0,
      extra = 0;
    while (active()) {
      const start = Date.now(),
        d = await read("drive");
      if (!active()) return;
      if (!d || !Number.isFinite(d.speed)) {
        if (++misses === 2) this.update(null);
        if (misses >= 3)
          throw Error("No telemetry — check firmware or pairing");
        await pause(150);
        continue;
      }
      misses = 0;
      if (!connected) {
        this.status("Connected (BLE)");
        connected = true;
      }
      if (Date.now() < packSocUntil) delete d.soc;
      this.update(d);
      await pause(24);
      if (Date.now() >= retry) {
        const b = await read(pack);
        if (!active()) return;
        if (b && Number.isFinite(b.voltage)) {
          if (!Number.isFinite(b.soc)) {
            delete b.soc;
            packSocUntil = 0;
          } else packSocUntil = Date.now() + 2500;
          this.update(b);
          count = 0;
        } else {
          pack = pack === "pack" ? "alternate" : "pack";
          retry = Date.now() + (++count < 2 ? 0 : 4000);
          if (count >= 2) {
            packSocUntil = 0;
            this.update({
              voltage: NaN,
              current: NaN,
              bms: NaN,
              bms2: NaN,
              capacity: NaN,
            });
          }
        }
      }
      if (Date.now() >= next) {
        await pause(24);
        const id = extras[extra++ % 3],
          v = await read(id);
        if (!active()) return;
        this.update(v ?? (id === "cells" ? { cells: [] } : { [id]: NaN }));
        next = Date.now() + 1200;
      }
      await pause(Math.max(30, 1000 / this.rate - (Date.now() - start)));
    }
  }
}
