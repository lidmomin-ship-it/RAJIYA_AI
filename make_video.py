import json
import os
import re
import subprocess
import urllib.parse
import urllib.request
from pathlib import Path

TOPIC = os.environ.get("VIDEO_TOPIC", "একটি হৃদয়স্পর্শী বাংলা গল্প").strip()
FORMAT = os.environ.get("VIDEO_FORMAT", "shorts").strip().lower()
API_KEY = os.environ.get("GEMINI_API_KEY", "").strip()
YT_API_KEY = os.environ.get("YOUTUBE_API_KEY", "").strip()
MODEL = os.environ.get("GEMINI_MODEL", "gemini-3.5-flash-lite").strip()

WIDTH, HEIGHT = (720, 1280) if FORMAT != "youtube" else (1280, 720)
VOICE = os.environ.get("TTS_VOICE", "bn-BD-NabanitaNeural").strip()

OUT_DIR = Path("output_video")
OUT_DIR.mkdir(parents=True, exist_ok=True)
SCENES_DIR = OUT_DIR / "scenes"
SCENES_DIR.mkdir(parents=True, exist_ok=True)


def call_gemini(prompt: str, max_tokens: int = 2048) -> str:
    global MODEL
    if not API_KEY:
        raise RuntimeError("GEMINI_API_KEY secret missing in GitHub repository settings.")
    models_to_try = [MODEL, "gemini-flash-lite-latest"]
    last_err = None
    for m in dict.fromkeys(models_to_try):
        try:
            url = f"https://generativelanguage.googleapis.com/v1beta/models/{m}:generateContent?key={API_KEY}"
            body = json.dumps({
                "contents": [{"parts": [{"text": prompt}]}],
                "generationConfig": {"temperature": 0.8, "maxOutputTokens": max_tokens},
            }).encode("utf-8")
            req = urllib.request.Request(url, data=body, headers={"Content-Type": "application/json"})
            with urllib.request.urlopen(req, timeout=60) as resp:
                data = json.loads(resp.read().decode("utf-8"))
            MODEL = m
            return data["candidates"][0]["content"]["parts"][0]["text"]
        except Exception as exc:
            last_err = exc
            print(f"Model {m} failed: {exc}")
    raise RuntimeError(f"All Gemini models failed: {last_err}")


def parse_json_block(raw: str) -> dict:
    cleaned = re.sub(r"```json|```", "", raw).strip()
    start = cleaned.find("{")
    end = cleaned.rfind("}")
    if start == -1 or end == -1:
        raise ValueError(f"Invalid JSON from Gemini: {cleaned[:300]}")
    return json.loads(cleaned[start : end + 1])


def fetch_youtube_trends(query: str) -> str:
    if not YT_API_KEY:
        return ""
    try:
        q = urllib.parse.quote(f"{query} বাংলা নাটক গল্প")
        url = (
            f"https://www.googleapis.com/youtube/v3/search"
            f"?part=snippet&type=video&order=viewCount&maxResults=5&q={q}&key={YT_API_KEY}"
        )
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
        with urllib.request.urlopen(req, timeout=30) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        titles = [item["snippet"]["title"] for item in data.get("items", []) if "snippet" in item]
        return "\n".join(f"- {t}" for t in titles)
    except Exception as exc:
        print(f"YouTube trend lookup skipped: {exc}")
        return ""


def agent1_youtube_analyst(topic: str) -> str:
    print("[Agent 1: YouTube Analyst] Analyzing viral Bengali topics...")
    yt_trends = fetch_youtube_trends(topic)
    trend_note = f"\nLive trending YouTube titles:\n{yt_trends}" if yt_trends else ""
    prompt = f"""
তুমি এজেন্ট ১: ইউটিউব অ্যানালিস্ট (YouTube Analyst)।
ব্যবহারকারীর বিষয়: "{topic}"{trend_note}

বাংলাদর্শকদের জন্য কোন অ্যাঙ্গেল/হুক এখন সবচেয়ে বেশি ভাইরাল হবে তা বিশ্লেষণ করে গল্পকারের (Agent 2) জন্য সংক্ষিপ্ত নির্দেশনা তৈরি করো:
১) মূল ভাইরাল টপিক
২) শক্তিশালী ওপেনিং হুক (প্রথম ৫ সেকেন্ড)
৩) আবেগ ও টুইস্টের দিকনির্দেশনা
৪) টার্গেট দর্শক
""".strip()
    brief = call_gemini(prompt, max_tokens=800)
    print("[Agent 1 -> Agent 2] Brief sent to Story Writer.")
    return brief


def agent2_story_writer(topic: str, analyst_brief: str) -> dict:
    print("[Agent 2: Story Writer] Writing 5-scene Bengali script from Analyst brief...")
    prompt = f"""
তুমি এজেন্ট ২: গল্পকার (Story Writer)।
অ্যানালিস্টের (Agent 1) দেওয়া রিসার্চ ও নির্দেশনা:
{analyst_brief}

মূল বিষয়: "{topic}"
এই নির্দেশনা মেনে ঠিক ৫ দৃশ্যের একটি আবেগঘন ও ভাইরাল-উপযোগী বাংলা গল্প লেখো।
এডিটরের (Agent 3) জন্য নিচের ONLY ONE valid JSON ফরম্যাটে উত্তর দাও (কোনো বাড়তি লেখা বা markdown নয়):
{{
  "title": "আকর্ষণীয় বাংলা YouTube টাইটেল",
  "description": "বাংলা ডেসক্রিপশন ও প্রাসঙ্গিক হ্যাশট্যাগসহ",
  "hashtags": "#বাংলাগল্প #নাটক #ভাইরাল #shorts",
  "scenes": [
    {{
      "narration_bn": "এই দৃশ্যের জন্য ২টি সহজ, আবেগঘন বাংলা বাক্য",
      "image_prompt_en": "cinematic illustration prompt in English matching this scene, no text, no watermark"
    }}
  ]
}}
""".strip()
    raw = call_gemini(prompt, max_tokens=2048)
    plan = parse_json_block(raw)
    print("[Agent 2 -> Agent 3] Script & scene prompts sent to Editor.")
    return plan


def download_image(prompt_en: str, dest: Path, seed: int) -> bool:
    safe = urllib.parse.quote(f"{prompt_en}, cinematic lighting, high quality digital art, no text")
    url = f"https://image.pollinations.ai/prompt/{safe}?width={WIDTH}&height={HEIGHT}&seed={seed}&nologo=true"
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
        with urllib.request.urlopen(req, timeout=60) as resp:
            data = resp.read()
        if len(data) > 5000:
            dest.write_bytes(data)
            return True
    except Exception as exc:
        print(f"Image download failed ({exc}), using fallback frame.")
    return False


def make_fallback_image(dest: Path, idx: int) -> None:
    colors = ["#1a1438", "#0f2042", "#2b1236", "#102b36", "#231942"]
    c = colors[idx % len(colors)]
    subprocess.run(
        [
            "ffmpeg", "-y", "-f", "lavfi",
            "-i", f"color=c={c}:s={WIDTH}x{HEIGHT}:d=1",
            "-frames:v", "1", str(dest),
        ],
        check=True,
    )


def make_tts(text_bn: str, dest: Path) -> None:
    subprocess.run(
        ["edge-tts", "--voice", VOICE, "--text", text_bn, "--write-media", str(dest)],
        check=True,
    )


def get_duration(audio_path: Path) -> float:
    res = subprocess.run(
        [
            "ffprobe", "-v", "error",
            "-show_entries", "format=duration",
            "-of", "default=noprint_wrappers=1:nokey=1",
            str(audio_path),
        ],
        capture_output=True, text=True, check=True,
    )
    return max(float(res.stdout.strip()), 2.0)


def render_scene(img_path: Path, audio_path: Path, out_clip: Path, duration: float) -> None:
    vf = (
        f"scale={WIDTH}:{HEIGHT}:force_original_aspect_ratio=increase,"
        f"crop={WIDTH}:{HEIGHT},"
        f"fps=25,format=yuv420p"
    )
    subprocess.run(
        [
            "ffmpeg", "-y",
            "-loop", "1", "-i", str(img_path),
            "-i", str(audio_path),
            "-t", f"{duration:.2f}",
            "-vf", vf,
            "-c:v", "libx264", "-preset", "veryfast", "-crf", "26",
            "-c:a", "aac", "-b:a", "128k",
            "-shortest",
            str(out_clip),
        ],
        check=True,
    )


def agent3_editor(plan: dict) -> Path:
    print("[Agent 3: Editor] Creating AI images, female voiceover & editing MP4...")
    scenes = plan.get("scenes", [])[:5]
    if not scenes:
        raise RuntimeError("No scenes returned by Story Writer.")

    clip_paths = []
    for idx, sc in enumerate(scenes, start=1):
        img = SCENES_DIR / f"scene_{idx}.jpg"
        aud = SCENES_DIR / f"scene_{idx}.mp3"
        clip = SCENES_DIR / f"clip_{idx}.mp4"
        narration = sc.get("narration_bn", "").strip()
        img_prompt = sc.get("image_prompt_en", "cinematic moody night story scene").strip()

        print(f"  [Scene {idx}/{len(scenes)}] Generating image...")
        if not download_image(img_prompt, img, seed=100 + idx * 17):
            make_fallback_image(img, idx)

        print(f"  [Scene {idx}/{len(scenes)}] Generating Bangladeshi female voice ({VOICE})...")
        make_tts(narration, aud)
        dur = get_duration(aud) + 0.4

        print(f"  [Scene {idx}/{len(scenes)}] Rendering clip ({dur:.1f}s)...")
        render_scene(img, aud, clip, dur)
        clip_paths.append(clip)

    concat_list = SCENES_DIR / "concat.txt"
    concat_list.write_text("\n".join(f"file '{p.name}'" for p in clip_paths), encoding="utf-8")

    final_mp4 = OUT_DIR / "final_video.mp4"
    subprocess.run(
        [
            "ffmpeg", "-y",
            "-f", "concat", "-safe", "0",
            "-i", str(concat_list),
            "-c", "copy",
            str(final_mp4),
        ],
        check=True,
    )
    print(f"[Agent 3 -> Agent 4] Final MP4 sent to Rosie ({final_mp4.stat().st_size // 1024} KB).")
    return final_mp4


def agent4_rosie_prepare(topic: str, analyst_brief: str, plan: dict, final_mp4: Path) -> None:
    print("[Agent 4: Rosie] Packaging upload metadata & awaiting user approval...")
    meta_txt = (
        f"TITLE:\n{plan.get('title', topic)}\n\n"
        f"DESCRIPTION:\n{plan.get('description', '')}\n\n"
        f"HASHTAGS:\n{plan.get('hashtags', '')}\n\n"
        f"STATUS: WAITING FOR USER APPROVAL BEFORE UPLOAD\n"
        f"YOUTUBE VISIBILITY: Unlisted (আনলিস্টেড)\n"
        f"FACEBOOK / PIPRATUBE: Public (পাবলিক)\n"
        f"VIDEO FILE: {final_mp4.name} ({final_mp4.stat().st_size // 1024} KB)\n"
    )
    (OUT_DIR / "title_description.txt").write_text(meta_txt, encoding="utf-8")

    report = (
        "=== 4-AGENT STUDIO PIPELINE REPORT ===\n\n"
        "[Agent 1: YouTube Analyst]\n"
        f"{analyst_brief}\n\n"
        "[Agent 2: Story Writer]\n"
        f"Title: {plan.get('title', topic)}\n"
        f"Scenes written: {len(plan.get('scenes', [])[:5])}\n\n"
        "[Agent 3: Editor]\n"
        f"Rendered: {final_mp4.name} ({final_mp4.stat().st_size // 1024} KB)\n"
        f"Voice: {VOICE}\n\n"
        "[Agent 4: Rosie]\n"
        "Package ready! Awaiting user approval to upload:\n"
        "- YouTube: Unlisted\n"
        "- Facebook / PipraTube: Public\n"
    )
    (OUT_DIR / "pipeline_report.txt").write_text(report, encoding="utf-8")
    print("[Agent 4: Rosie] Ready! Approve & upload final_video.mp4.")


def main() -> None:
    print(f"Starting 4-Agent Studio Pipeline for topic: {TOPIC} ({WIDTH}x{HEIGHT})")
    analyst_brief = agent1_youtube_analyst(TOPIC)
    plan = agent2_story_writer(TOPIC, analyst_brief)
    final_mp4 = agent3_editor(plan)
    agent4_rosie_prepare(TOPIC, analyst_brief, plan, final_mp4)
    print("DONE! All 4 agents completed.")


if __name__ == "__main__":
    main()
