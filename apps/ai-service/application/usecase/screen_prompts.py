"""Use case: screen prompt fragments one by one for injection (LLM01).

`/v1/ai/complete` rejects a WHOLE prompt as soon as one part of it looks like
an injection. When a caller assembles its prompt from third-party sources (web
snippets, document passages), a single poisoned source would then fail the
whole request, for every tenant whose criteria bring that source back.

This use case lets the caller screen each source BEFORE assembling the prompt
and drop only the suspicious ones. It applies the very filter the completion
applies (same port, same instance from the container), so a fragment that
passes here does not trip the completion for the same reason. Nothing is
generated, nothing is sent to a provider.
"""
from __future__ import annotations

from dataclasses import dataclass

from domain.port.prompt_injection_filter import PromptInjectionFilter


@dataclass(frozen=True, slots=True)
class ScreenedFragment:
    suspicious: bool
    score: float
    rationale: str


class ScreenPromptsUseCase:
    def __init__(self, injection_filter: PromptInjectionFilter) -> None:
        self._injection = injection_filter

    def execute(self, fragments: list[str]) -> tuple[ScreenedFragment, ...]:
        out: list[ScreenedFragment] = []
        for fragment in fragments:
            scan = self._injection.scan(fragment)
            out.append(ScreenedFragment(scan.suspicious, scan.score, scan.rationale))
        return tuple(out)
