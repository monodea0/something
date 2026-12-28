# Maia Kotlin
# Maia Chess

An offline mobile chess client powered by ONNX Runtime and Maia 3 neural network models. Built to play against human-like bots across different rating brackets, track local Glicko-2 ratings, and run automated multi-round tournaments on-device.

## What it does

- **Offline ONNX Inference:** Import any Maia 3 `.onnx` weight file directly from storage and run predictions locally without an internet connection.
- **Glicko-2 Rating System:** Tracks ratings, rating deviation, peak Elo, and game history across Bullet (`1+0`), Blitz (`3+2`, `5+0`), Rapid (`10+0`, `15+10`), and Unlimited time controls.
- **Tournament Mode:** Multi-round brackets (Club Circuit, etc.) pitting you against Maia bots at different Elo settings, with live AI-vs-AI match simulation (`Watch AI` / `Sim AI`) and redraws.
- **Board & Asset Customization:** Load custom 12-piece image/SVG packs from your device, toggle board tile colors, analyze positions, copy/paste FEN strings, and export full PGN history as a `.zip`.

## Maia 3 ONNX Weights

Grab whichever model fits your phone, then load it in **Settings -> Maia ONNX Model**:

| File | Params | Size | Notes |
| --- | --- | --- | --- |
| `maia3-3m-ablation.fp16.onnx` | 3.2M | 6.7 MB | Fastest, good for older phones |
| `maia3-5m.fp16.onnx` | 5.2M | 10.8 MB | Good balance of speed and move quality |
| `maia3-23m.fp16.onnx` | 22.9M | 45.8 MB | Stronger tactical awareness |
| `maia3-79m.fp16.onnx` | 78.9M | 156.1 MB | Flagship model, heaviest on memory |

Weights are available on [Hugging Face (bqrio/maia3-onnx)](https://huggingface.co).

## Setup

1. Download one of the `.onnx` files from the Hugging Face repo linked above.
2. Open the app, go to the **Settings** tab, and select your `.onnx` file.
3. (Optional) Drop in a custom chess piece set under **Import Chess Pieces**.

#screenshots
<img width="1080" height="2400" alt="Screenshot_2026-12-28-18-10-41-407_com example maiakotlin" src="https://github.com/user-attachments/assets/0e97a0ab-4182-43eb-adb3-c9ff5b25e6bf" />
<img width="1080" height="2400" alt="Screenshot_2026-12-28-18-10-52-005_com example maiakotlin" src="https://github.com/user-attachments/assets/752e7b89-5e88-49cd-9075-c169563a9f30" />
<img width="1080" height="2400" alt="Screenshot_2026-12-28-18-10-56-727_com example maiakotlin" src="https://github.com/user-attachments/assets/2de95325-11d1-4a2b-9cd9-7976aba5e921" />
<img width="1080" height="2400" alt="Screenshot_2026-12-28-18-12-54-848_com example maiakotlin" src="https://github.com/user-attachments/assets/b396c111-ce84-4179-b330-23059470c2bb" />
<img width="1080" height="2400" alt="Screenshot_2026-12-28-18-12-59-222_com example maiakotlin" src="https://github.com/user-attachments/assets/07e68151-15a2-4098-b576-69c8d4d48885" />
