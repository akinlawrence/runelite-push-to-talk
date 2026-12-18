"""
Local Whisper server for the Voice to Chatbox plugin.
Listens on 127.0.0.1 only, so nothing outside your PC can reach it.

Usage:
    python whisper_server.py                 # small.en on CPU
    python whisper_server.py base.en         # lighter and faster
    python whisper_server.py small.en cuda float32   # NVIDIA GPU
    
   
   
for nvdia   
nvidia-smi
python -m pip show ctranslate2 faster-whisper nvidia-cublas-cu12 nvidia-cudnn-cu12


"""
import io
import json
import sys
from http.server import BaseHTTPRequestHandler, HTTPServer

from faster_whisper import WhisperModel

MODEL_NAME = sys.argv[1] if len(sys.argv) > 1 else "small.en"
DEVICE = sys.argv[2] if len(sys.argv) > 2 else "cpu"
COMPUTE = sys.argv[3] if len(sys.argv) > 3 else ("float16" if DEVICE == "cuda" else "int8")
PORT = 8765

# Hints Whisper toward game words it would otherwise mishear. Add your own.
PROMPT = (
    "Old School RuneScape chat. Words: zulrah, scimitar, ironman, gp, pking, "
    "runescape, osrs, rune, dragon, barrows, vorkath, slayer, cox, tob, "
    "abyssal whip, bandos, armadyl, kc, drops, bank, world, safer, buffet, safing, sit down, GI, afk"
)

print(f"Loading {MODEL_NAME} on {DEVICE}...")
model = WhisperModel(MODEL_NAME, device=DEVICE, compute_type=COMPUTE)
print(f"Ready on http://127.0.0.1:{PORT}/transcribe")


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        try:
            length = int(self.headers.get("Content-Length", 0))
            data = self.rfile.read(length)
            segments, _ = model.transcribe(
                io.BytesIO(data),
                language="en",
                beam_size=1, # 3
                vad_filter=True,
                initial_prompt=PROMPT,
            )
            text = " ".join(s.text.strip() for s in segments).strip().rstrip(".")
            body = json.dumps({"text": text}).encode()
            self.send_response(200)
        except Exception as e:
            body = json.dumps({"error": str(e)}).encode()
            self.send_response(500)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *args):
        pass


HTTPServer(("127.0.0.1", PORT), Handler).serve_forever()
