const outputRate = 16_000;
const samplesPerChunk = 320; // 20 ms at 16 kHz mono PCM16 (640 bytes)

class Capture extends AudioWorkletProcessor {
  phase = 0;
  sum = 0;
  count = 0;
  samples = 0;
  chunk = new DataView(new ArrayBuffer(samplesPerChunk * 2));

  process(inputs) {
    const channel = inputs[0]?.[0];
    if (!channel) return true;
    for (const value of channel) {
      this.phase += outputRate;
      this.sum += value;
      this.count++;
      if (this.phase >= sampleRate) {
        this.phase -= sampleRate;
        const mean = Math.max(-1, Math.min(1, this.sum / this.count));
        this.chunk.setInt16(this.samples++ * 2, mean * (mean < 0 ? 32768 : 32767), true);
        this.sum = 0;
        this.count = 0;
        if (this.samples === samplesPerChunk) {
          this.port.postMessage(this.chunk.buffer, [this.chunk.buffer]);
          this.chunk = new DataView(new ArrayBuffer(samplesPerChunk * 2));
          this.samples = 0;
        }
      }
    }
    return true;
  }
}
registerProcessor('listen-capture', Capture);
