# Detectree2 Native Runtime Validation Report

**Date:** 2026-12-21  
**Host OS:** Windows 11  
**Repository:** `c:\Users\MANIK MEHRA\RITAM`  
**Overall Native Runtime Status:** **BLOCKED** (on current Windows host; isolated Linux/WSL2 or Docker GPU runtime required)

---

## 1. Executive Summary

The RITAM Python vision service (`ai/ritam-vision-service`) has a working GPU-enabled PyTorch environment (`Python 3.12.10`, `torch 2.7.1+cu118`, `CUDA: True` on an `NVIDIA GeForce RTX 4050 Laptop GPU` with `6141 MiB` VRAM), and all software-layer integration tests pass (`8 passed in 9.21s`).

However, **native `detectree2` / `detectron2` model loading and `.pth` inference remain `BLOCKED` on this Windows host** because:
1. `detectron2` has no pre-built PyPI wheel for Windows Python 3.12 (`pip index versions detectron2` returns `ERROR: No matching distribution found for detectron2`).
2. Neither **WSL2** (`wsl -l -v`: `The Windows Subsystem for Linux is not installed.`) nor **Docker** (`NOT_INSTALLED`) nor **Conda/Mamba** (`NOT_FOUND`) is currently installed on the host.
3. MSVC `cl.exe` is not available in `PATH` or under `C:\Program Files (x86)\Microsoft Visual Studio\2022` to compile `detectron2` C++/CUDA extensions from source on Windows.

Per project integrity rules, no mocked or synthetic inference results were substituted, and native runtime status remains `BLOCKED`.

---

## 2. Host & Environment Probe Results

| Component | Observed Result | Status |
| :--- | :--- | :--- |
| GPU Hardware | `NVIDIA GeForce RTX 4050 Laptop GPU` (`6141 MiB` VRAM, driver `610.91`) | Available |
| Vision Service `.venv` | `ai/ritam-vision-service/.venv` (`Python 3.12.10`, `torch 2.7.1+cu118`, `cuda: True`, `rasterio`, `shapely`, `pyproj`) | Working |
| Host Python Launcher (`py -0p`) | Python `3.13t`, `3.13`, `3.12` | Available |
| `detectree2` on PyPI | `2.1.2`, `0.0.1` | Wheel available (pure Python wrapper) |
| `detectron2` on PyPI | `ERROR: No matching distribution found for detectron2` | **Missing for Windows Python 3.12** |
| WSL2 (`wsl -l -v`) | `The Windows Subsystem for Linux is not installed.` | **Not installed** |
| Docker | `NOT_INSTALLED` | **Not installed** |
| Conda / Mamba / Micromamba | `NOT_FOUND` | **Not installed** |
| MSVC `cl.exe` | Not in `PATH`; not found under `C:\Program Files (x86)\Microsoft Visual Studio\2022` | **Not available** |

---

## 3. Evaluation of Runtime Options

### Option A: WSL2 with Ubuntu 22.04 + CUDA (Recommended for Local Workstation)
- **Pros:** Native Linux ABI for `detectron2` + `detectree2` + `GDAL`/`Rasterio`; direct NVIDIA CUDA passthrough from Windows driver `610.91`; completely isolated from `ai/ritam-vision-service/.venv`.
- **Cons:** Requires Administrator privileges and a Windows reboot to enable WSL2 (`wsl --install -d Ubuntu-22.04`).
- **Verdict:** **Recommended** local development runtime once WSL2 is enabled by an administrator.

### Option B: Docker Desktop (WSL2 Backend) + NVIDIA Container Toolkit (Recommended for CI/Staging/Production)
- **Pros:** Fully reproducible Linux container with pinned PyTorch, Torchvision, Detectron2, GDAL, and Detectree2; exposes HTTP inference endpoint to Spring Boot on `localhost` without polluting Windows.
- **Cons:** Docker Desktop is not currently installed on this host and requires WSL2/Hyper-V + reboot.
- **Verdict:** **Recommended** for deployment and team standardization.

### Option C: Dedicated Linux Python Environment (Remote GPU VM / Cloud)
- **Pros:** Zero Windows build friction; standard `pip`/`conda` installation for `detectron2` + `detectree2`.
- **Cons:** Requires external Linux GPU host or network hop for large orthomosaic transfers.

### Option D: Windows Source Build of `detectron2`
- **Pros:** Runs directly in Windows `.venv`.
- **Cons:** Fragile C++/CUDA extension compilation against MSVC + CUDA Toolkit + Python 3.12; unsupported upstream by `detectron2`.
- **Verdict:** **Not recommended.**

---

## 4. Recommended Isolated Setup Procedure (WSL2 Ubuntu 22.04)

Once an administrator enables WSL2 (`wsl --install -d Ubuntu-22.04` in elevated PowerShell + reboot):

```bash
# Inside Ubuntu 22.04 (WSL2)
sudo apt-get update && sudo apt-get install -y \
  python3.10 python3.10-venv python3.10-dev \
  build-essential git gdal-bin libgdal-dev

python3.10 -m venv ~/venvs/ritam-detectree2
source ~/venvs/ritam-detectree2/bin/activate

pip install --upgrade pip wheel setuptools
# Match PyTorch + CUDA wheel compatible with host driver
pip install torch==2.4.1 torchvision==0.19.1 --index-url https://download.pytorch.org/whl/cu121

# Install detectron2 from official source
pip install --no-build-isolation 'git+https://github.com/facebookresearch/detectron2.git'

# Install detectree2 and geospatial stack
pip install detectree2==2.1.2 rasterio shapely pyproj geopandas fastapi uvicorn
```

---

## 5. Current Adapter Behavior Verification

`ai/ritam-vision-service/tree_intelligence/detectree2_adapter.py` performs a lazy runtime check (`import detectron2, detectree2` and `.pth` checkpoint presence) and returns `DETECTREE2_UNAVAILABLE` when absent, preserving existing RT-DETR, SAM 2.1, and Spring Boot compliance workflows without crashing.

Automated test execution on `2026-12-21`:
- `ai\ritam-vision-service\.venv\Scripts\python.exe -m pytest tests/ -v`: **8 passed, 12 warnings in 9.21s** (verified `test_detectree2_adapter_honest_status_and_fastapi_routes`).
