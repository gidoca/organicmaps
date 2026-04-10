#include <pebble.h>
#include "route_data.h"

static Window *s_window;
static Layer *s_canvas_layer;
static RouteData s_route_data;

static void canvas_update_proc(Layer *layer, GContext *ctx)
{
  GRect bounds = layer_get_bounds(layer);

  if (!s_route_data.has_data)
  {
    graphics_context_set_text_color(ctx, GColorBlack);
    GFont font = fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD);
    graphics_draw_text(ctx, "Waiting for\nroute...", font, bounds,
                       GTextOverflowModeWordWrap, GTextAlignmentCenter, NULL);
    return;
  }

  // Draw route polyline.
#ifdef PBL_COLOR
  graphics_context_set_stroke_color(ctx, GColorCobaltBlue);
#else
  graphics_context_set_stroke_color(ctx, GColorBlack);
#endif
  graphics_context_set_stroke_width(ctx, 3);

  for (uint16_t i = 1; i < s_route_data.num_points; i++)
    graphics_draw_line(ctx, s_route_data.points[i - 1], s_route_data.points[i]);

  // Draw current position as a filled circle.
#ifdef PBL_COLOR
  graphics_context_set_fill_color(ctx, GColorRed);
#else
  graphics_context_set_fill_color(ctx, GColorBlack);
#endif
  graphics_fill_circle(ctx, s_route_data.current_pos, 5);

  // Draw a white border around the position dot for visibility.
  graphics_context_set_stroke_color(ctx, GColorWhite);
  graphics_context_set_stroke_width(ctx, 1);
  graphics_draw_circle(ctx, s_route_data.current_pos, 5);
}

static void inbox_received_handler(DictionaryIterator *iter, void *context)
{
  route_data_parse(&s_route_data, iter);
  layer_mark_dirty(s_canvas_layer);
}

static void inbox_dropped_handler(AppMessageResult reason, void *context)
{
  APP_LOG(APP_LOG_LEVEL_WARNING, "AppMessage dropped: %d", (int)reason);
}

static void window_load(Window *window)
{
  Layer *root = window_get_root_layer(window);
  GRect bounds = layer_get_bounds(root);

  s_canvas_layer = layer_create(bounds);
  layer_set_update_proc(s_canvas_layer, canvas_update_proc);
  layer_add_child(root, s_canvas_layer);
}

static void window_unload(Window *window)
{
  layer_destroy(s_canvas_layer);
}

static void init(void)
{
  route_data_init(&s_route_data);

  s_window = window_create();
  window_set_background_color(s_window, GColorWhite);
  window_set_window_handlers(s_window, (WindowHandlers) {
    .load = window_load,
    .unload = window_unload,
  });
  window_stack_push(s_window, true);

  app_message_register_inbox_received(inbox_received_handler);
  app_message_register_inbox_dropped(inbox_dropped_handler);
  // 2KB inbox is enough for ~200 route points (800 bytes) plus overhead.
  app_message_open(2048, 64);
}

static void deinit(void)
{
  window_destroy(s_window);
}

int main(void)
{
  init();
  app_event_loop();
  deinit();
}
