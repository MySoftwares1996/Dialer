/** FlatList settings that keep long lists (thousands of calls/contacts) scrolling at 60 fps on mid-range phones. */
export const LIST_PERF = {
  initialNumToRender: 14,
  maxToRenderPerBatch: 12,
  updateCellsBatchingPeriod: 30,
  windowSize: 9,
  removeClippedSubviews: false, // detaching rows leaves blank gaps (and missing headers) with swipe rows
} as const;
