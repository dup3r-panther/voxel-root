import omvll
from functools import lru_cache

class EngineConfig(omvll.ObfuscationConfig):

    def __init__(self):
        super().__init__()

    def obfuscate_string(self, _, __, string: bytes):
        return False

    def obfuscate_arithmetic(self, mod, fun) -> omvll.ArithmeticOpt:
        return True

    def flatten_cfg(self, mod: omvll.Module, func: omvll.Function):
        return True

    def break_control_flow(self, mod: omvll.Module, func: omvll.Function):
        return True

@lru_cache(maxsize=1)
def omvll_get_config() -> omvll.ObfuscationConfig:
    return EngineConfig()
