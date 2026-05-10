# PillRecognizer

Camera-based pill identification for non-literate caretakers and elderly patients. Point the camera at a medicine, hear (in the patient's language, ideally in a family member's recorded voice) which medicine it is and when to take it.

> Status: recognition-core experiment. Not yet a product. Read [Current state](#current-state) before adding features.

---

## Why this exists

A real problem. In many households, an elderly person takes 8–25 medicines daily on a fixed schedule. The caretaker is often non-literate and cannot read English/Latin medicine names. The patient forgets which tablet is which. Confusion leads to missed doses, double doses, or the wrong tablet entirely.

A common failure mode: a strip is cut in half and the printed name ends up on the discarded side, leaving an unlabeled foil that nobody can identify. Another: a stray tablet is found on the sofa and nobody knows whose it is or what it is.

This app solves a narrow slice of that problem: **given a photo of a medicine, tell the caretaker (audibly, in their language) what it is and what dose to take.**

It is deliberately not a "medication management platform." It is one camera, one decision, made reliable.

---

## Product principles

These constrain every design decision. Read them before suggesting features.

1. **A wrong identification is catastrophic; an "uncertain" is merely inconvenient.** Every architectural choice serves this asymmetry. We bias hard toward refusing to answer over guessing.
2. **Recognition runs on-device, fully offline.** Caretakers in rural areas don't have reliable internet. Network dependence is failure.
3. **Per-patient catalog, not global classification.** A patient has ~20 medicines. We are not solving "identify any pill in the world" — that is a far harder, mostly unrelated problem.
4. **One job, done well.** No medication adherence gamification, no AI chatbot, no symptom checker. A scanner that hears, sees, and speaks.

---

## Core architecture: per-patient few-shot similarity

This is the single most important design decision. Read this section twice if you're new to the project.

We are **not training a classifier**. We use a pretrained image encoder to compute embeddings (fixed-length feature vectors), and recognize pills by **cosine similarity** against a small per-patient catalog of stored prototype embeddings.

### Why this approach

- New medicines are added to a patient's profile constantly. Re-training a classifier per new pill is infeasible.
- A patient has ~20 medicines, not 50,000. Similarity search across 20 stored prototypes is microseconds.
- Confidence comes naturally from the *margin* between the top match and second-place match. The system is inherently aware of "this could be either of two things."
- Adding a medicine = encoding ~12 frames and storing the vectors. No training loop in production.

### How training works

When a family member registers a new medicine for a patient:

1. They capture 10–15 frames of the medicine from different angles, lighting, and backgrounds.
2. Each frame is preprocessed (center-cropped to 60% of the smaller dimension to reduce background influence).
3. Each frame is run through the image encoder, producing a 1024-dim L2-normalized vector.
4. Each frame is run through OCR.
5. Vectors + OCR text + thumbnail saved to the local DB, linked to the medicine record.

### How identification works

When the caretaker scans a pill:

1. Query frame is captured (or multiple, for robustness).
2. Each query frame is encoded the same way as training frames.
3. For each medicine in the patient's catalog, compute max cosine similarity across that medicine's prototype embeddings, then average across query frames.
4. Run OCR on the query, fuzzy-match against each stored medicine's name.
5. Fuse: `final_score = visualWeight * visualScore + ocrWeight * ocrScore`.
6. Apply safety gates.

### Safety gates

Two thresholds, both must pass:

- **Absolute floor.** Top score must clear `absoluteThreshold`. Catches "no good match exists at all."
- **Margin gate.** Top score must beat second-place by at least `marginThreshold`. Catches "two medicines look equally similar — could be either."

If either fails: the app shows the top 2–3 candidates as photos and asks the caretaker to tap the correct one. **Better to ask than to guess wrong.**

Tunables live in `Recognizer.kt`:

```kotlin
var absoluteThreshold: Float = 0.55f   // currently low for debug visibility
var marginThreshold: Float = 0.03f
var visualWeight: Float = 0.6f
var ocrWeight: Float = 0.4f
```

These are placeholders. Real values come from the evaluation harness (see [Open work](#open-work-the-path-forward)).

---

## Tech stack

### Mobile (this repo)

- **Kotlin + Jetpack Compose** — modern Android UI
- **CameraX** — camera capture
- **MediaPipe Tasks Vision** — image embedding (currently MobileNetV3-Small)
- **ML Kit Text Recognition** — on-device OCR (Latin script)
- **Room** — local SQLite persistence
- **Navigation Compose** — screen routing

### Planned (not yet implemented)

- **Backend:** FastAPI + Postgres (with `pgvector` for embedding queries) + S3-compatible object storage (Cloudflare R2 recommended)
- **Auth:** Phone-number OTP via Firebase Auth or MSG91
- **TTS fallback** for synthesized announcements: Android system TTS for v1, consider Sarvam for Indic-language quality if needed
- **Fine-tuned encoder:** PyTorch + metric learning, exported to TFLite

### Deliberately not used

- **Multimodal LLMs for pill identification** (GPT-4V, Gemini-Vision, etc.). They hallucinate. Not safe for medical decisions where a wrong answer can harm someone.
- **Cloud-based inference for recognition.** Must work offline.
- **Synthetic TTS for the family-member voice recording.** The patient must hear a familiar voice; that is the point of letting families record their own audio.

---

## Current state

This repo contains the **recognition core only**. It exists to validate the recognition approach before building the full product. Treat it as a research artifact, not a product.

### What works

- Train a medicine: capture/load 10–15 frames, OCR + embeddings stored locally with thumbnails.
- Scan: capture/load a frame, see top-3 matches with full score breakdown.
- Inspect: tap any medicine on home screen to see all stored training thumbnails (debug-essential).
- Center-crop preprocessing reduces background dominance on embeddings.
- Safety gates produce PASS / UNCERTAIN with reason text.

### What doesn't yet work, and why it matters

**MobileNetV3 (ImageNet-pretrained) embeddings are weak for fine-grained pill discrimination.** This is not a bug; it's a model-choice limit. ImageNet features encode "this is a tablet" but not "this is *Dolo* vs *Calpol*."

Empirically observed:

- Front-side recognition of generic pills (white round tablets) fails — the visual signature is genuinely weak.
- Strip-back recognition often works, but mostly because OCR carries the load — not because visual features discriminate well.
- Two visibly different medicines (different colors, different strip designs) have failed to recognize confidently in some lighting conditions.

**The visual encoder is the bottleneck.** This must be fixed before product UI is layered on top. The fix is in [Open work](#open-work-the-path-forward).

---

## Project structure

```
app/src/main/java/com/example/pillrecognizer/
├── MainActivity.kt           NavHost root
├── PillApp.kt                Application class, holds singletons
│
├── ml/                       Pure logic, no UI dependencies
│   ├── ImageEmbedder.kt      MediaPipe wrapper, center-crop, L2-normalized output
│   ├── OcrService.kt         ML Kit wrapper
│   └── Recognizer.kt         ⭐ THE HEART. Scoring + safety gates.
│
├── data/                     Room persistence
│   ├── Medicine.kt           id, name, notes, createdAt
│   ├── EmbeddingRow.kt       vector (packed float32 bytes), ocrText, thumbnailPath
│   ├── MedicineDao.kt        queries
│   └── AppDatabase.kt        Room db builder
│
└── ui/                       Composables — all UI lives here
    ├── HomeScreen.kt         List of trained medicines + nav
    ├── TrainScreen.kt        Capture/load training frames
    ├── ScanScreen.kt         Recognition + score panel
    ├── MedicineDetailScreen  Grid of stored training thumbnails
    └── CameraCapture.kt      Shared CameraX preview composable
```

The `ml/` folder is where the actual product logic lives. Everything else is plumbing. When iterating, change there.

---

## Setup

### Prerequisites

- Android Studio Hedgehog (2023.1.1) or newer
- Real Android device with USB debugging on (emulator camera is unusable for this work)
- Camera permission granted

### Steps

1. Clone the repo and open the folder in Android Studio. Let Gradle sync.
2. Download the encoder model into the assets folder:
   ```bash
   mkdir -p app/src/main/assets
   curl -L -o app/src/main/assets/mobilenet_v3_small.tflite \
     https://storage.googleapis.com/mediapipe-models/image_embedder/mobilenet_v3_small/float32/1/mobilenet_v3_small.tflite
   ```
3. Plug in the phone. Hit Run. Grant camera permission when prompted.

### Running an experiment

1. Tap **Train new pill**, give it a name, capture 10–15 frames at varied angles. Use both the camera and the gallery picker for variety.
2. Tap **Done** to return to the home screen.
3. **Tap the medicine on the home screen** to inspect the captured thumbnails. *Do this every time.* Bad training data is the most common cause of bad recognition. The center-cropped region is what gets embedded — make sure the pill fills it in most frames.
4. Tap **Scan / Recognize**, capture a query, read the score panel.
5. The panel shows top-3 candidates with `visual`, `ocr`, and `final` scores per candidate, the extracted OCR text, and the PASS/UNCERTAIN verdict with reason.

---

## Open work — the path forward

This is what someone joining the project should pick up. Sequenced by leverage.

### 1. Move evaluation off the phone *(1 day)*

Build a Python notebook that:

- Loads a labeled directory of pill photos (`pillname/frame_NN.jpg`)
- Encodes them with the MediaPipe MobileNetV3 model (or a candidate replacement)
- Computes **intra-class** vs. **inter-class** cosine similarity distributions and plots them as overlapping histograms
- Computes a confusion matrix
- Allows swapping encoders in one line

This harness is the single highest-leverage piece of work in the project. Without it, every "let's try a different model" is a multi-day Android round-trip. With it, it's 30 seconds. Stop iterating on the phone. Iterate in the notebook, ship the winner to the phone.

### 2. Evaluate stronger off-the-shelf encoders *(2–3 days)*

Candidates to try in the harness:

- **DINOv2-small** — self-supervised, strong fine-grained features
- **MobileCLIP-S0** (Apple) — image-text aligned features, designed for mobile
- **EfficientNet-B0** as a baseline — to confirm it's not just "any bigger model wins"

If any produces clean intra/inter separation (intra ≥ 0.85, inter ≤ 0.6, minimal overlap), convert to TFLite and integrate into the app.

### 3. Fine-tune with metric learning *(1–2 weeks)*

If off-the-shelf encoders don't separate cleanly, fine-tune. This is the "bridge to the next island" — the core ML skill the project rewards.

Outline:

- Collect a small dataset: 20+ pills × 30 photos each, with rotation/lighting/perspective augmentations.
- Train a stronger backbone (ResNet50 or EfficientNet-B0) with **supervised contrastive loss** or **triplet loss**. The `pytorch-metric-learning` library is a good starting point.
- Goal: intra-class cosine ≥ 0.95, inter-class cosine ≤ 0.5, no overlap.
- Distill, quantize, export to TFLite (target 5–15 MB).
- Ship to mobile. Bump `model_version` in `EmbeddingRow` (already in schema) and recompute existing embeddings.

### 4. Detect-then-embed pipeline *(optional, parallel)*

A pill detector (small MediaPipe ObjectDetector or YOLO-Nano fine-tuned on pills) that crops tight to the pill region before embedding. Stacks with any encoder choice. Reduces background influence to near zero.

### 5. Backend + sync + multi-patient *(only after recognition is solved)*

Don't start this until step 2 or 3 reports "intra/inter separation looks good on real data." Building product UI on a broken recognition core is wasted effort.

---

## What's intentionally NOT in this repo

These are real and important features for the *product*. None of them are the current bottleneck.

- Multi-patient profiles
- Authentication / user accounts
- Cloud sync across family-member devices
- Voice recordings (record + playback)
- Dosage UI / scheduling / reminders
- Hospital admin views
- Audit logs
- Global pill database (curated cross-patient catalog)

The bottleneck is whether visual recognition itself works reliably. Until that's true, building the rest is premature.

---

## Key concepts glossary

For engineers joining from web/backend backgrounds:

- **Embedding** — a fixed-length vector (e.g., 1024 floats) representing an image. Similar images produce similar vectors.
- **Cosine similarity** — dot product of two L2-normalized vectors. Range -1 to 1. We use it as a similarity score where 1 means identical, 0 means unrelated.
- **L2 normalization** — scaling a vector so its length is 1. Done so cosine similarity reduces to a simple dot product.
- **Few-shot recognition** — recognizing a class given only a handful of example images (~12 per medicine here), without retraining the model on each new class.
- **Metric learning** — training paradigm where the loss function explicitly shapes the embedding space (same-class close, different-class far) rather than predicting labels.
- **Triplet loss / contrastive loss** — specific metric learning objectives. Triplet: minimize distance to a positive sample relative to a negative. Contrastive: pull same-class pairs together, push different-class pairs apart.
- **OCR** — Optical Character Recognition. Extracting printed text from images.
- **TFLite** — TensorFlow Lite, runtime format for running ML models on mobile/edge devices.
- **MediaPipe** — Google's framework for on-device ML pipelines; includes a high-level ImageEmbedder task we currently use.
- **Per-patient catalog** — the set of medicines specific to one patient. Recognition searches only this small set (~20 items), not a global database.
- **Safety gate** — a threshold check that converts a numeric similarity score into PASS / UNCERTAIN, biased toward UNCERTAIN.

---

## For new contributors: where to start

1. Read this README in full.
2. Run the app on a real phone with two of your own medicines.
3. Confirm the failure mode for yourself: visual scores are weak, OCR carries the work.
4. Open `ml/Recognizer.kt` and read it end-to-end. It's ~150 lines and contains everything that matters.
5. Start on **Open work step 1** — the evaluation harness. Do not touch Android code until you have measurement infrastructure.

If something in the architecture surprises you, surface it before changing it. The principles in [Product principles](#product-principles) and the rationale in [Core architecture](#core-architecture-per-patient-few-shot-similarity) were arrived at deliberately, not by default.