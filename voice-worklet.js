class AqariPcm16Processor extends AudioWorkletProcessor {
  constructor() {
    super();
    this.input = [];
    this.position = 0;
    this.output = new Int16Array(320);
    this.outputIndex = 0;
  }
  process(inputs) {
    const channel = inputs[0] && inputs[0][0];
    if (!channel) return true;
    for (let i = 0; i < channel.length; i++) this.input.push(channel[i]);
    const step = sampleRate / 16000;
    while (this.position + 1 < this.input.length) {
      const left = Math.floor(this.position);
      const fraction = this.position - left;
      const value = this.input[left] * (1 - fraction) + this.input[left + 1] * fraction;
      const clipped = Math.max(-1, Math.min(1, value));
      this.output[this.outputIndex++] = clipped < 0 ? clipped * 32768 : clipped * 32767;
      this.position += step;
      if (this.outputIndex === this.output.length) {
        const chunk = this.output;
        this.port.postMessage(chunk.buffer, [chunk.buffer]);
        this.output = new Int16Array(320);
        this.outputIndex = 0;
      }
    }
    const consumed = Math.floor(this.position);
    if (consumed > 0) {
      this.input = this.input.slice(consumed);
      this.position -= consumed;
    }
    return true;
  }
}
registerProcessor('aqari-pcm16-processor', AqariPcm16Processor);
