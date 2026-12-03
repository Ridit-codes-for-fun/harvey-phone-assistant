# Setting up the "Harvey" wake word (one-time)

This fills in `app/src/main/assets/kws/`, which is intentionally **not** committed with
binary model files (keeps the repo small, and licensing on redistributed model binaries is
something you should pull straight from the source, not take on my word).

## 1. Get the generic open-vocabulary KWS model
Download a sherpa-onnx streaming KWS release, e.g. the small bilingual/English streaming
zipformer KWS model, from:
https://github.com/k2-fsa/sherpa-onnx/releases (search page for "kws")

You want a folder containing:
- `encoder-epoch-*.onnx` -> rename to `encoder.onnx`
- `decoder-epoch-*.onnx` -> rename to `decoder.onnx`
- `joiner-epoch-*.onnx` -> rename to `joiner.onnx`
- `tokens.txt`

Copy all four into `app/src/main/assets/kws/`.

## 2. Install the sherpa-onnx command-line tool (one-time, on your dev machine, not the phone)
```bash
pip install sherpa-onnx --break-system-packages
```

## 3. Generate the keyword token sequence for "harvey"
```bash
cd app/src/main/assets/kws
sherpa-onnx-cli text2token \
  --tokens tokens.txt \
  --tokens-type bpe \
  <(echo "harvey") \
  keywords_raw.txt
```
(If your downloaded model uses a different tokenizer, e.g. `cjkchar` or `ppinyin`, pass that
instead of `bpe` -- check the model's own README on the release page; this is the one place
you have to make sure you match the right tokenizer to your chosen model.)

Open `keywords_raw.txt` and append a boosting score and a display label, one keyword per line,
in the format sherpa-onnx expects:
```
h ar v iy #0.0 @harvey
```
Save the final file as `keywords.txt` in the same `assets/kws/` folder. Full format reference:
https://k2-fsa.github.io/sherpa/onnx/kws/index.html

## 4. Rebuild and install
Rebuild the app. On first launch with listening enabled, `HarveyKwsEngine.initialize()` loads
these five files from assets. If any are missing or malformed, the notification will read
"Wake-word model missing" instead of silently pretending to listen -- check Logcat for
`HarveyKwsEngine` tag for the exact exception.

## 5. Tuning
Start with `keywordsThreshold = 0.25` (set in `WakeWordConfig`, also adjustable in-app under
Settings). If you get:
- **Too many false wake-ups** (Harvey jumps in on unrelated speech/TV/music) -> raise the
  threshold (e.g. 0.35–0.5).
- **Harvey doesn't wake on a clear "Harvey"** -> lower the threshold (e.g. 0.15–0.2), or say
  the word more clearly/closer to the mic -- open-vocabulary KWS is less robust than a
  purpose-trained hotword model, this is expected (see README §2 for why).

## 6. Changing the wake word later
Repeat steps 3–4 with a new phrase. The Settings screen's "wake word label" text field is
just a display label used in the UI/notifications -- it does not regenerate `keywords.txt`
for you, because that step needs you to choose and verify a tokenizer match. This is called
out explicitly in Settings so it's never misleading.
