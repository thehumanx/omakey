"""Pack recipes for build_sounds.py. Each pack maps to a function (rng) -> {event: [takes]} or
None when its source recordings aren't present."""
from __future__ import annotations

import numpy as np

from build_sounds import synth_click


def _test_pack(rng: np.random.Generator) -> dict[str, list[np.ndarray]]:
    return {"letter": [synth_click(rng) for _ in range(4)]}


def _interface(rng: np.random.Generator) -> dict[str, list[np.ndarray]]:
    return {"action": [synth_click(rng)]}


PACKS = {"test": _test_pack}
INTERFACE = _interface
