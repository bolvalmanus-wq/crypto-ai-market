// Deterministic synthetic candles for UI smoke tests only. Never use as market data.
function createDemoBars(options = {}) {
  const count = Number.isInteger(options.count) ? options.count : 240;
  const startTimestamp = Number.isFinite(options.startTimestamp) ? options.startTimestamp : Date.UTC(2024, 0, 1);
  if (count < 2 || count > 10000) throw new RangeError("Demo candle count must be between 2 and 10000");
  let previousClose = 100;
  const bars = [];
  for (let i = 0; i < count; i++) {
    const open = previousClose;
    const drift = 0.025 + Math.sin(i / 17) * 0.045 + Math.sin(i / 5.3) * 0.025;
    const impulse = Math.sin(i * 1.71) * 0.11 + Math.cos(i * 0.37) * 0.035;
    const close = Math.max(1, open + drift + impulse);
    const wick = 0.025 + Math.abs(Math.sin(i * 0.91)) * 0.09;
    bars.push({timestamp:startTimestamp+i*60000,open:Number(open.toFixed(6)),high:Number((Math.max(open,close)+wick).toFixed(6)),low:Number((Math.min(open,close)-wick).toFixed(6)),close:Number(close.toFixed(6)),volume:Math.round(900+220*(1+Math.sin(i/8))+70*Math.cos(i/3)),confirmed:true});
    previousClose = close;
  }
  return bars;
}
export { createDemoBars };
