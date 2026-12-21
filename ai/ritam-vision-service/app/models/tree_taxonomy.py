from typing import Dict, List

# Canonical RITAM tree-specific taxonomy (distinct from COCO 80-class labels)
TREE_CLASS_ID_TO_NAME: Dict[int, str] = {
    0: "sapling",
    1: "mature_tree",
    2: "tree_stump",
    3: "fallen_tree",
    4: "dead_tree",
}

TREE_CLASS_NAME_TO_ID: Dict[str, int] = {v: k for k, v in TREE_CLASS_ID_TO_NAME.items()}

COUNTABLE_TREE_CLASSES: List[str] = ["sapling", "mature_tree"]

TREE_CLASS_DEFINITIONS: Dict[str, str] = {
    "sapling": "Newly planted or young tree with small crown (< 1.5 m diameter) or visible stake/guard.",
    "mature_tree": "Established living tree with developed canopy crown (>= 1.5 m diameter).",
    "tree_stump": "Cut tree base remaining in ground after felling.",
    "fallen_tree": "Uprooted or felled tree trunk lying on ground.",
    "dead_tree": "Standing dead or leafless snags lacking live foliage during growing season.",
}

# Explicitly disallowed mappings (e.g., COCO pottedplant is NEVER mapped to tree)
DISALLOWED_COCO_TO_TREE_MAPPINGS: Dict[str, str] = {
    "pottedplant": "NEVER_MAP_TO_TREE",
    "potted plant": "NEVER_MAP_TO_TREE",
}


def is_tree_specific_class(label: str) -> bool:
    return label.strip().lower() in TREE_CLASS_NAME_TO_ID
