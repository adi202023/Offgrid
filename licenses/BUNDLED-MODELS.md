# Models bundled in the APK (app/src/main/assets, app/libs)

| What | Files | Source | Licence |
|---|---|---|---|
| Speech engine | app/libs/sherpa-onnx-2.0.4.aar | k2-fsa/sherpa-onnx | Apache-2.0 |
| Hearing: Hindi + English | assets/models/asr/hi | udgamlabs/Shruti-ONNX (`hi/sherpa-onnx`) | Apache-2.0 |
| Hearing: Kannada + English | assets/models/asr/kn (+ shared asr/preprocess.onnx) | udgamlabs/Shruti-ONNX (`kn/sherpa-onnx`) | Apache-2.0 |
| Voice: Kannada | assets/models/tts/kan | facebook/mms-tts-kan, from onnx-community/mms-tts-kan-ONNX `model_int8.onnx` | **CC-BY-NC-4.0 (non-commercial)** |
| Voice: Hindi | assets/models/tts/hin | facebook/mms-tts-hin, from Xenova/mms-tts-hin | **CC-BY-NC-4.0 (non-commercial)** |
| Voice: English | assets/models/tts/eng | facebook/mms-tts-eng, from Xenova/mms-tts-eng | **CC-BY-NC-4.0 (non-commercial)** |
| Kannada text | assets/tessdata/kan.traineddata | tesseract-ocr/tessdata_fast | Apache-2.0 |
| Tesseract on Android | cz.adaptech.tesseract4android 4.8.0 (JitPack) | adaptech-cz/Tesseract4Android | Apache-2.0 |

The MMS voices may not be used commercially. Before a commercial release, replace them or drop
the bundled voice (the app then reads aloud only with the phone's own voices).

## How the voices were prepared
All three were rewired for sherpa-onnx: inputs renamed to `x, x_length, noise_scale, length_scale, noise_scale_w`,
attention mask made from `x`, output `y` = waveform `[1, 1, N]`, plus metadata (`model_type=vits, comment=mms,
add_blank=1, sample_rate=16000`) and tokens.txt from vocab.json.
- kan: the published int8 file pads 12 text-encoder convolutions (1, 0) instead of (1, 1), which breaks every
  input. These were fixed, and its ConvInteger layers were turned into int8 weights expanded to float at run time
  (about 3x faster at the same size).
- hin, eng: float32 exports compressed to int8 weights, one scale per row, expanded at load (114 MB to 29 MB each).
Check: each voice's output was read back by the bundled hearing models and came back as the sentence spoken.
