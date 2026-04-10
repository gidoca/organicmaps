#include "route_data.h"
#include <string.h>

enum {
  KEY_MSG_TYPE = 0,
  KEY_POS_X = 1,
  KEY_POS_Y = 2,
  KEY_POINT_COUNT = 3,
  KEY_POLYLINE_DATA = 4,
  KEY_HEADING = 5,
};

enum {
  MSG_TYPE_ROUTE_UPDATE = 1,
  MSG_TYPE_NAV_ENDED = 2,
};

void route_data_init(RouteData *data)
{
  memset(data, 0, sizeof(RouteData));
  data->has_data = false;
}

bool route_data_parse(RouteData *data, DictionaryIterator *iter)
{
  Tuple *msg_type_tuple = dict_find(iter, KEY_MSG_TYPE);
  if (!msg_type_tuple)
    return false;

  uint8_t msg_type = msg_type_tuple->value->uint8;

  if (msg_type == MSG_TYPE_NAV_ENDED)
  {
    data->has_data = false;
    return false;
  }

  if (msg_type != MSG_TYPE_ROUTE_UPDATE)
    return false;

  Tuple *pos_x_tuple = dict_find(iter, KEY_POS_X);
  Tuple *pos_y_tuple = dict_find(iter, KEY_POS_Y);
  Tuple *count_tuple = dict_find(iter, KEY_POINT_COUNT);
  Tuple *polyline_tuple = dict_find(iter, KEY_POLYLINE_DATA);
  Tuple *heading_tuple = dict_find(iter, KEY_HEADING);

  if (!pos_x_tuple || !pos_y_tuple || !count_tuple || !polyline_tuple)
    return false;

  data->current_pos.x = pos_x_tuple->value->int16;
  data->current_pos.y = pos_y_tuple->value->int16;
  data->heading = heading_tuple ? heading_tuple->value->uint8 : 0;

  uint16_t num_points = count_tuple->value->uint16;
  if (num_points > MAX_ROUTE_POINTS)
    num_points = MAX_ROUTE_POINTS;
  data->num_points = num_points;

  // Unpack polyline: pairs of int16 (x, y) in little-endian.
  const uint8_t *bytes = polyline_tuple->value->data;
  uint16_t available = polyline_tuple->length;
  uint16_t expected = num_points * 4;  // 2 bytes x + 2 bytes y per point.

  if (available < expected)
    num_points = available / 4;

  for (uint16_t i = 0; i < num_points; i++)
  {
    uint16_t offset = i * 4;
    int16_t x = (int16_t)(bytes[offset] | (bytes[offset + 1] << 8));
    int16_t y = (int16_t)(bytes[offset + 2] | (bytes[offset + 3] << 8));
    data->points[i].x = x;
    data->points[i].y = y;
  }
  data->num_points = num_points;
  data->has_data = true;

  return true;
}
