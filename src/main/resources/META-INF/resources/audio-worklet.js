/**
 * AudioWorklet processors for low-latency browser audio streaming.
 *
 * AudioInputProcessor: accumulates 128-sample worklet chunks into
 * 1024-sample frames and posts them to the main thread.
 *
 * AudioOutputProcessor: receives 1024-sample frames from the main
 * thread, buffers them in a small ring buffer (4096 samples), and
 * outputs sample-by-sample in process().
 */

class AudioInputProcessor extends AudioWorkletProcessor {
    constructor() {
        super();
        this.accumulator = new Float32Array(1024);
        this.accumPos = 0;
    }

    process(inputs, outputs, parameters) {
        const input = inputs[0];
        if (!input || input.length === 0) return true;

        const channel = input[0];
        if (!channel) return true;

        for (let i = 0; i < channel.length; i++) {
            this.accumulator[this.accumPos++] = channel[i];
            if (this.accumPos === 1024) {
                // Post the full frame to the main thread
                this.port.postMessage(this.accumulator.slice());
                this.accumPos = 0;
            }
        }

        return true; // keep processor alive
    }
}

class AudioOutputProcessor extends AudioWorkletProcessor {
    constructor() {
        super();
        // Ring buffer: 4096 samples ≈ 93ms at 44.1kHz
        this.ringBuffer = new Float32Array(4096);
        this.readPos = 0;
        this.writePos = 0;
        this.count = 0;

        this.port.onmessage = (event) => {
            const frame = event.data;
            if (!frame || frame.length === 0) return;
            for (let i = 0; i < frame.length; i++) {
                this.ringBuffer[this.writePos] = frame[i];
                this.writePos = (this.writePos + 1) % 4096;
                if (this.count < 4096) {
                    this.count++;
                } else {
                    // Buffer full — advance read to avoid stale audio
                    this.readPos = (this.readPos + 1) % 4096;
                }
            }
        };
    }

    process(inputs, outputs, parameters) {
        const output = outputs[0];
        if (!output || output.length === 0) return true;

        const channel = output[0];
        if (!channel) return true;

        for (let i = 0; i < channel.length; i++) {
            if (this.count > 0) {
                channel[i] = this.ringBuffer[this.readPos];
                this.readPos = (this.readPos + 1) % 4096;
                this.count--;
            } else {
                channel[i] = 0; // underflow — silence
            }
        }

        return true; // keep processor alive
    }
}

registerProcessor('audio-input-processor', AudioInputProcessor);
registerProcessor('audio-output-processor', AudioOutputProcessor);
