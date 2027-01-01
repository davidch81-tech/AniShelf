# 071.002 — Episode interaction refinements

The two reveal actions share the row's outer clip, use separate full-height hit areas, and have a straight divider. Their semantic colors are independent of the artwork palette. Favorite states use orange on other Android surfaces as well.

A long press on a selected episode starts a removal drag. The initial episode determines the operation for the entire gesture, so crossing the same episode again never reverses the operation. Edge scrolling uses the same operation as pointer movement.

Entry starts two episodes before the first gap when those episodes are available. A partial cache can show the preceding one or three episodes if it lacks the preferred starting episode. Completed seasons continue to start near the end.
