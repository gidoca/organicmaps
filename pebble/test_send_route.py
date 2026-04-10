#!/usr/bin/env python3
"""
Send a mock route to the Pebble emulator via the pypkjs websocket.

Constructs a raw Pebble protocol AppMessage Push packet and sends it
through the websocket relay to the QEMU emulator.

Protocol reference:
  Websocket: opcode 0x01 = relay raw bytes to watch
  Pebble framing: [length:2BE][endpoint:2BE][payload]
  AppMessage (endpoint 0x0030):
    command=0x01 (push), transaction_id, uuid, count, tuples...
  AppMessageTuple: key:4LE, type:1, length:2LE, data
"""

import struct
import asyncio
import websockets
import uuid
import math

# Our app UUID - must match package.json and PebbleService.java
APP_UUID = uuid.UUID("b5e4ff9a-c8f4-4c7e-a0e1-3d6f8b2c9a0e")

# AppMessage keys
KEY_MSG_TYPE = 0
KEY_POS_X = 1
KEY_POS_Y = 2
KEY_POINT_COUNT = 3
KEY_POLYLINE_DATA = 4
KEY_HEADING = 5

# AppMessageTuple types
TYPE_BYTE_ARRAY = 0
TYPE_UINT = 2
TYPE_INT = 3


def make_tuple(key, typ, data_bytes):
    """Build an AppMessageTuple: key(4LE) + type(1) + length(2LE) + data"""
    return struct.pack('<IBH', key, typ, len(data_bytes)) + data_bytes


def make_uint8_tuple(key, value):
    return make_tuple(key, TYPE_UINT, struct.pack('<B', value))


def make_int16_tuple(key, value):
    return make_tuple(key, TYPE_INT, struct.pack('<h', value))


def make_uint16_tuple(key, value):
    return make_tuple(key, TYPE_UINT, struct.pack('<H', value))


def make_bytes_tuple(key, data):
    return make_tuple(key, TYPE_BYTE_ARRAY, data)


def make_appmessage_push(app_uuid, tuples_bytes, count, transaction_id=0x42):
    """
    Build a full AppMessage Push payload:
      command(1) + transaction_id(1) + uuid(16) + count(1) + tuples
    """
    payload = struct.pack('<BB', 0x01, transaction_id)
    payload += app_uuid.bytes  # 16 bytes, big-endian UUID
    payload += struct.pack('<B', count)
    payload += tuples_bytes
    return payload


def make_pebble_packet(endpoint, payload):
    """
    Wrap in Pebble transport framing: length(2BE) + endpoint(2BE) + payload
    """
    return struct.pack('>HH', len(payload), endpoint) + payload


def build_route_message(route_points, pos_x, pos_y, heading=0):
    """Build a complete route update message."""
    # Pack polyline as little-endian int16 pairs
    polyline = b''
    for x, y in route_points:
        polyline += struct.pack('<hh', x, y)

    tuples = b''
    tuples += make_uint8_tuple(KEY_MSG_TYPE, 1)      # route update
    tuples += make_int16_tuple(KEY_POS_X, pos_x)
    tuples += make_int16_tuple(KEY_POS_Y, pos_y)
    tuples += make_uint16_tuple(KEY_POINT_COUNT, len(route_points))
    tuples += make_bytes_tuple(KEY_POLYLINE_DATA, polyline)
    tuples += make_uint8_tuple(KEY_HEADING, heading)

    appmsg = make_appmessage_push(APP_UUID, tuples, count=6)
    packet = make_pebble_packet(0x0030, appmsg)
    return packet


def generate_curvy_route():
    """Generate a nice curvy route that looks like a real navigation path."""
    points = []
    # Start from bottom-left, curve up and right
    for i in range(25):
        t = i / 24.0
        # S-curve going from bottom-left to top-right
        x = int(15 + t * 114)  # 15 to 129
        y = int(150 - t * 130 + 20 * math.sin(t * math.pi * 2.5))
        points.append((x, y))
    return points


async def send_route():
    uri = "ws://localhost:60450"
    print(f"Connecting to {uri}...")

    async with websockets.connect(uri) as ws:
        print("Connected to pypkjs websocket")

        # Generate a curvy route
        route = generate_curvy_route()
        print(f"Route has {len(route)} points:")
        for i, (x, y) in enumerate(route):
            print(f"  [{i:2d}] ({x:3d}, {y:3d})")

        # Current position: roughly 40% along the route
        pos_idx = 10
        pos_x, pos_y = route[pos_idx]
        print(f"\nCurrent position: ({pos_x}, {pos_y})")

        # Build and send the packet
        packet = build_route_message(route, pos_x, pos_y, heading=45)

        # Websocket relay: prefix with opcode 0x01
        ws_message = bytearray([0x01]) + packet
        print(f"\nSending {len(ws_message)} bytes via websocket relay...")
        await ws.send(ws_message)
        print("Sent! Check the emulator screenshot.")

        # Wait a moment for the watch to process
        await asyncio.sleep(0.5)


if __name__ == '__main__':
    asyncio.run(send_route())
