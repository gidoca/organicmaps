package app.organicmaps.pebble;

import android.content.Context;
import android.location.Location;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.getpebble.android.kit.PebbleKit;
import com.getpebble.android.kit.util.PebbleDictionary;

import app.organicmaps.sdk.Framework;
import app.organicmaps.sdk.location.LocationHelper;
import app.organicmaps.sdk.location.LocationListener;
import app.organicmaps.sdk.routing.JunctionInfo;
import app.organicmaps.sdk.routing.RoutingController;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.UUID;

/**
 * Sends navigation data (current position + route polyline) to a Pebble/Repebble watch
 * via PebbleKit Android.
 *
 * This is a singleton that is activated when navigation starts and deactivated when it stops.
 * It is not an Android Service — it piggybacks on the NavigationService lifecycle.
 */
public final class PebbleService implements LocationListener
{
  // UUID must match the Pebble C watchapp's UUID in package.json.
  private static final UUID PEBBLE_APP_UUID =
      UUID.fromString("b5e4ff9a-c8f4-4c7e-a0e1-3d6f8b2c9a0e");

  private static final long MIN_SEND_INTERVAL_MS = 2000;

  // AppMessage keys — must match the Pebble C watchapp.
  private static final int KEY_MSG_TYPE = 0;
  private static final int KEY_POS_X = 1;
  private static final int KEY_POS_Y = 2;
  private static final int KEY_POINT_COUNT = 3;
  private static final int KEY_POLYLINE_DATA = 4;
  private static final int KEY_HEADING = 5;

  private static final int MSG_TYPE_ROUTE_UPDATE = 1;
  private static final int MSG_TYPE_NAV_ENDED = 2;

  // Simplification: epsilon in degrees, roughly ~50m at mid latitudes.
  private static final double RDP_EPSILON = 0.0005;
  // Crop radius in degrees, roughly ~2km.
  private static final double CROP_RADIUS_DEG = 0.02;
  // Max points to send (to stay well within AppMessage limits).
  private static final int MAX_POINTS = 80;

  // Pebble screen dimensions (classic: 144x168, use these as default).
  private static final int SCREEN_W = 144;
  private static final int SCREEN_H = 168;

  @Nullable
  private static PebbleService sInstance;

  @NonNull
  private final Context mContext;
  @NonNull
  private final LocationHelper mLocationHelper;
  private long mLastSendTime;

  private PebbleService(@NonNull Context context, @NonNull LocationHelper locationHelper)
  {
    mContext = context.getApplicationContext();
    mLocationHelper = locationHelper;
  }

  public static void start(@NonNull Context context, @NonNull LocationHelper locationHelper)
  {
    if (sInstance != null)
      return;

    sInstance = new PebbleService(context, locationHelper);
    locationHelper.addListener(sInstance);
    PebbleKit.startAppOnPebble(context.getApplicationContext(), PEBBLE_APP_UUID);
  }

  public static void stop()
  {
    if (sInstance == null)
      return;

    sInstance.sendNavigationEnded();
    sInstance.mLocationHelper.removeListener(sInstance);
    sInstance = null;
  }

  @Override
  public void onLocationUpdated(@NonNull Location location)
  {
    long now = System.currentTimeMillis();
    if (now - mLastSendTime < MIN_SEND_INTERVAL_MS)
      return;

    if (!RoutingController.get().isNavigating())
      return;

    sendRouteUpdate(location);
    mLastSendTime = now;
  }

  private void sendRouteUpdate(@NonNull Location location)
  {
    JunctionInfo[] rawPoints = Framework.nativeGetRouteJunctionPoints(Double.MAX_VALUE);
    if (rawPoints == null || rawPoints.length == 0)
      return;

    double curLat = location.getLatitude();
    double curLon = location.getLongitude();

    // Extract lat/lon arrays.
    double[] lats = new double[rawPoints.length];
    double[] lons = new double[rawPoints.length];
    for (int i = 0; i < rawPoints.length; i++)
    {
      lats[i] = rawPoints[i].mLat;
      lons[i] = rawPoints[i].mLon;
    }

    // Crop around current position.
    List<Integer> croppedIndices = RouteSimplifier.cropAroundPosition(lats, lons, curLat, curLon,
                                                                     CROP_RADIUS_DEG);
    if (croppedIndices.isEmpty())
      return;

    double[] croppedLats = new double[croppedIndices.size()];
    double[] croppedLons = new double[croppedIndices.size()];
    for (int i = 0; i < croppedIndices.size(); i++)
    {
      int idx = croppedIndices.get(i);
      croppedLats[i] = lats[idx];
      croppedLons[i] = lons[idx];
    }

    // Simplify with RDP.
    List<Integer> simplifiedIndices = RouteSimplifier.simplify(croppedLats, croppedLons, RDP_EPSILON);

    // Further reduce if still too many points.
    double epsilon = RDP_EPSILON;
    while (simplifiedIndices.size() > MAX_POINTS)
    {
      epsilon *= 2;
      simplifiedIndices = RouteSimplifier.simplify(croppedLats, croppedLons, epsilon);
    }

    double[] simplifiedLats = new double[simplifiedIndices.size()];
    double[] simplifiedLons = new double[simplifiedIndices.size()];
    for (int i = 0; i < simplifiedIndices.size(); i++)
    {
      int idx = simplifiedIndices.get(i);
      simplifiedLats[i] = croppedLats[idx];
      simplifiedLons[i] = croppedLons[idx];
    }

    // Project to screen pixels.
    GeoProjection.Result proj = GeoProjection.project(simplifiedLats, simplifiedLons,
                                                      curLat, curLon, SCREEN_W, SCREEN_H);

    // Pack polyline into byte array: N pairs of (int16 x, int16 y) in little-endian.
    int numPoints = proj.screenX.length;
    ByteBuffer buf = ByteBuffer.allocate(numPoints * 4);
    buf.order(ByteOrder.LITTLE_ENDIAN);
    for (int i = 0; i < numPoints; i++)
    {
      buf.putShort(proj.screenX[i]);
      buf.putShort(proj.screenY[i]);
    }

    int heading = 0;
    if (location.hasBearing())
      heading = (int) (location.getBearing() * 255.0 / 360.0);

    PebbleDictionary dict = new PebbleDictionary();
    dict.addUint8(KEY_MSG_TYPE, (byte) MSG_TYPE_ROUTE_UPDATE);
    dict.addInt16(KEY_POS_X, proj.posX);
    dict.addInt16(KEY_POS_Y, proj.posY);
    dict.addUint16(KEY_POINT_COUNT, (short) numPoints);
    dict.addBytes(KEY_POLYLINE_DATA, buf.array());
    dict.addUint8(KEY_HEADING, (byte) heading);

    PebbleKit.sendDataToPebble(mContext, PEBBLE_APP_UUID, dict);
  }

  private void sendNavigationEnded()
  {
    PebbleDictionary dict = new PebbleDictionary();
    dict.addUint8(KEY_MSG_TYPE, (byte) MSG_TYPE_NAV_ENDED);
    PebbleKit.sendDataToPebble(mContext, PEBBLE_APP_UUID, dict);
  }
}
