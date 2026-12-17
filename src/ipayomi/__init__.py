"""ipayomi: IPA-aware Japanese read-aloud via aquestalk-server."""

__version__ = "0.1.0"

from .ipa import IPAError, ipa_to_kana, ipa_to_koe, ipa_to_phrases

__all__ = ["__version__", "IPAError", "ipa_to_kana", "ipa_to_koe",
           "ipa_to_phrases"]
