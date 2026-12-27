# 063.002 — Episode sheet gestures and controls

## Context

Device feedback reported an unexpected dismissal during upward swipes, inconsistent settling, and crashes around opening the sheet or interacting with a list status button.

## Changes

Keep the same lazy content structure during a drag so a change in the target sheet state preserves the viewport contents. The episode sheet rejects a transition to the hidden anchor. Explicit close and Back remain available, and Back exits selection first. Apply a pending scroll position through the lazy layout on its next remeasure. Restore the sheet expansion separately so updates to the filtered data cannot cancel that animation.

A list row and its status button now have separate gesture targets outside selection mode. Use item-backed lazy providers for both layouts. Keep compact long press for an individual status change and expose multi-selection in the toolbar. Use a tertiary color pair for bookmarks in every layout. The episode detail route reads the originating detail view model’s artwork accent.

## Open issues

Device gesture and crash reproduction is pending. No crash trace was available. The fixes address gesture and layout hazards identified by source review.
