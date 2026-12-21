# RITAM — Tree Intelligence Limitations

1. **Windows Python 3.12 `detectron2` Build Dependency:** `detectron2` has no pre-built PyPI wheel for Windows Python 3.12 (`cl.exe` unavailable in PATH). Native Detectree2 `.pth` inference requires a Linux/Docker CUDA container or an MSVC-compiled `detectron2` wheel; on the current Windows host, `Detectree2Adapter` honestly reports `DETECTREE2_UNAVAILABLE`.
2. **Unvalidated on Indian Aerial Imagery:** Upstream Detectree2 models (`230103_randresize_full.pth`, `urban_trees_Cambridge20230630.pth`) were trained in tropical rainforests (Borneo/French Guiana) and Cambridge (UK); local Indian evaluation (`Precision`, `Recall`, `F1`, `IoU`, `MAE`) is `BLOCKED_BY_DATASET`.
3. **Resolution Boundary:** Individual crown counting requires high-resolution aerial/UAV orthomosaics (`<= 0.25 m/px` configurable); Sentinel-2 (`10 m/px`) is strictly routed to vegetation-index change analysis.
4. **Scientific Interpretation:** `POTENTIAL_NEW_GROWTH` and `POTENTIAL_LOSS` are detection-derived spatial candidates, never legal proof of planting or illegal felling without human/field verification.
