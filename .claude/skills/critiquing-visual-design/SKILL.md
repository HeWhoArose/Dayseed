---
name: critiquing-visual-design
description: Use when an AI-generated UI looks generic, sterile, cluttered, or "templated" and needs to feel polished and intentional — when art-directing an agent on visual design, critiquing a screenshot, or iterating on a layout's contrast, hierarchy, alignment, spacing, balance, or overall coherence.
---

# Critiquing Visual Design

## Overview

AI agents reason about UI as code, not as a picture — they have no eyes. They assemble layouts and patterns competently but produce **utilitarian, sterile, homogeneous** output: the look that gives away a vibe-coded app. Polish is what closes the gap between that and a professional app.

**Core principle:** Design is a science of applied abstraction, not taste you either have or lack. Every UI people call "good" satisfies the same eight visual principles below. Use them as a **shared vocabulary to critique a rendered screenshot and steer the next iteration** — not as a one-line "make it pretty" instruction.

**The critical move:** the agent can't see, so close the loop visually. Render the UI, capture a screenshot, feed it back, and critique it against the eight principles. Treat the agent's first output as a base to expand, never the finished product.

## The Loop

1. **Render & capture** — build/run the UI and take a screenshot. Without a picture, critique is guesswork.
2. **Critique against the eight principles** — go through the checklist below; name specific violations ("the tagline, location, and card title all compete for the same attention level").
3. **Direct the revision** — translate each violation into a concrete change ("make the primary CTA the single highest-contrast element; mute the nav indicator").
4. **Re-render and repeat** — compare the new screenshot to the prior one. Stop when the principles agree with each other.

```dot
digraph loop {
  rankdir=LR;
  "Render + screenshot" -> "Critique vs 8 principles" -> "Direct concrete revision" -> "Re-render";
  "Re-render" -> "Critique vs 8 principles" [label="not yet unified"];
}
```

## The Eight Principles (critique checklist)

| Principle | What it does | Symptoms of failure | Fix direction |
|-----------|--------------|---------------------|---------------|
| **Contrast** | Makes elements distinguishable; draws the eye to what matters | Many colors/sizes, no obvious focal point, everything competes equally | Give ONE primary action the highest contrast; mute secondary/state indicators (warm & quiet beats electric) |
| **Hierarchy** | Guides the viewer through content by importance | Wordmark, tagline, labels, and titles all fight for the same attention | Establish crisp tiers (e.g. hero → section label → cards); eye should move in the order the goal wants |
| **Alignment** | Creates order; shared edges/axes feel intentional | Elements off-axis, ragged edges, "sloppy" feel | Align to shared edges/axes; strong alignment is invisible, its absence is instantly obvious |
| **Proximity** | Groups related items, separates unrelated ones | Unrelated info crammed together; dense stacks with no breathing room | Use white space (not borders) to group; separate concerns so each zone has one job |
| **Repetition** | Builds cohesion through consistency | Mixed typefaces/weights, multiple accent colors, inconsistent shapes & photo treatments | Define a system: one type family, one accent color, consistent shapes (e.g. rounded pills) and spacing |
| **Balance** | Distributes visual weight across the composition | Bottom-heavy/lopsided; one dense block dominates; the eye sinks | Distribute weight intentionally; symmetrical = stable/formal, asymmetrical = dynamic but resolved (use a CTA as fulcrum) |
| **White space** | Negative space gives content room to breathe | Every pixel working; text-on-photo + dense stacks + crowded nav = cluttered | Add negative space around the logo, CTA, and between sections; space signals premium/calm |
| **Unity** | The sense that every element belongs | Feels like a template with content poured in; choices look independent | Not a separate step — it emerges when the other seven agree. Every choice should reinforce one idea |

## How to Critique Well

- **Be specific and visual, not vague.** "Align button to the container edges" is what the agent can't translate. Instead name the element, the principle it violates, and the intended outcome.
- **Diagnose against the checklist** — walk all eight, even the ones that pass (say so), so you don't fixate on one.
- **Prioritize white space and contrast first** — they're usually the biggest, cheapest upgrades and they unlock the others.
- **Push past the sterile base.** Agents optimize for features and produce bare UX. Look for places to add nuance and delight a human would (e.g. booking recaps throughout a checkout, not just a single confirm screen).
- **Goal:** distance the work from the homogeneous mass of AI-built apps. Sterile = invisible.

## Common Mistakes

- **Writing a static `visual-design.md` and stopping.** A checklist alone won't fix output — the agent still can't see. You must render, screenshot, and feed it back each iteration.
- **One-shot prompting for "beautiful."** Polish is persistence + taste applied through repeated critique, not a single instruction.
- **Copying screenshots of apps you admire.** Reproducing others' designs yields a reasonable-but-derivative result; it won't make your app stand out.
- **Accepting the first render.** Treat agent output as raw ingredients, not the finished dish.
- **Critiquing only the principle that bothers you.** Unity breaks when you fix contrast but leave hierarchy and spacing untouched.

## Real-World Impact

In a before/after of the same app, V1 (agent output, no feedback) read as a cluttered template: tonal clashes, muddled hierarchy, mixed typefaces and accent colors, a bottom-heavy dense card stack, no breathing room. V2 (after principle-based critique) used contrast surgically (one white CTA pill on a dark hero), a three-tier hierarchy, a single accent color and one type family, asymmetrical balance with the CTA as fulcrum, and generous negative space — reading as quiet, premium, and intentional. Same agent, same app; the difference was the critique loop.
