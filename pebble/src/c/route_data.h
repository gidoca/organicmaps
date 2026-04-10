#pragma once

#include <pebble.h>

#define MAX_ROUTE_POINTS 200

typedef struct {
  GPoint points[MAX_ROUTE_POINTS];
  uint16_t num_points;
  GPoint current_pos;
  uint8_t heading;  // 0-255 mapped from 0-360 degrees.
  bool has_data;
} RouteData;

// Initialize route data to empty state.
void route_data_init(RouteData *data);

// Parse an incoming AppMessage dictionary into route data.
// Returns true if the message was a route update, false if navigation ended or parse error.
bool route_data_parse(RouteData *data, DictionaryIterator *iter);
