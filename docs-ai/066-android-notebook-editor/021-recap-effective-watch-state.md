# 066.021 — Recap eligibility and effective watch state

The progress bar counted imported cumulative progress and individual episode overrides while the recap accepted only individual watched rows. The recap now uses the same effective watch state as the progress bar. Explicit unwatched entries still override imported progress. In the episode view, the current and later episodes are excluded before applying the recent-episode limit.

The work page can select Specials when present. The episode page also offers recap for season zero. The all-watched view initially renders the most recent ten eligible episodes in episode order and expands toward earlier material. Eligibility and pagination do not require allocating a list of every episode in a stored cumulative progress range.

The screenshot scenario of 12 episodes of cumulative progress with only episode 12 individually marked is covered by a regression test, along with explicit unwatched gaps and Specials. Android 0.2.11 uses version code 55.
