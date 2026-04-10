package app.organicmaps.pebble;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Simplifies route polylines for display on a Pebble watch screen.
 * Uses Ramer-Douglas-Peucker algorithm and bounding-box cropping.
 */
public final class RouteSimplifier
{
  private RouteSimplifier() {}

  /**
   * Ramer-Douglas-Peucker polyline simplification.
   *
   * @param lats   Latitude array.
   * @param lons   Longitude array.
   * @param epsilon Tolerance in the same units as input coordinates (degrees).
   * @return Indices of retained points.
   */
  @NonNull
  public static List<Integer> simplify(@NonNull double[] lats, @NonNull double[] lons, double epsilon)
  {
    if (lats.length != lons.length)
      throw new IllegalArgumentException("lats and lons must have equal length");

    int n = lats.length;
    if (n <= 2)
    {
      List<Integer> result = new ArrayList<>();
      for (int i = 0; i < n; i++)
        result.add(i);
      return result;
    }

    boolean[] keep = new boolean[n];
    keep[0] = true;
    keep[n - 1] = true;
    rdpRecursive(lats, lons, 0, n - 1, epsilon, keep);

    List<Integer> result = new ArrayList<>();
    for (int i = 0; i < n; i++)
    {
      if (keep[i])
        result.add(i);
    }
    return result;
  }

  private static void rdpRecursive(double[] lats, double[] lons, int start, int end,
                                   double epsilon, boolean[] keep)
  {
    if (end - start < 2)
      return;

    double maxDist = 0;
    int maxIndex = start;

    double x1 = lons[start], y1 = lats[start];
    double x2 = lons[end], y2 = lats[end];

    for (int i = start + 1; i < end; i++)
    {
      double dist = perpendicularDistance(lons[i], lats[i], x1, y1, x2, y2);
      if (dist > maxDist)
      {
        maxDist = dist;
        maxIndex = i;
      }
    }

    if (maxDist > epsilon)
    {
      keep[maxIndex] = true;
      rdpRecursive(lats, lons, start, maxIndex, epsilon, keep);
      rdpRecursive(lats, lons, maxIndex, end, epsilon, keep);
    }
  }

  static double perpendicularDistance(double px, double py, double x1, double y1,
                                     double x2, double y2)
  {
    double dx = x2 - x1;
    double dy = y2 - y1;
    double lengthSq = dx * dx + dy * dy;
    if (lengthSq == 0)
      return Math.sqrt((px - x1) * (px - x1) + (py - y1) * (py - y1));

    double t = ((px - x1) * dx + (py - y1) * dy) / lengthSq;
    t = Math.max(0, Math.min(1, t));
    double projX = x1 + t * dx;
    double projY = y1 + t * dy;
    return Math.sqrt((px - projX) * (px - projX) + (py - projY) * (py - projY));
  }

  /**
   * Crops a polyline to a bounding box around a position.
   * Retains only segments that intersect the bounding box, preserving connectivity
   * by keeping the first point outside the box on each side of an inside segment.
   *
   * @param lats     Latitude array.
   * @param lons     Longitude array.
   * @param centerLat Center latitude.
   * @param centerLon Center longitude.
   * @param radiusDeg Radius in degrees (approximate).
   * @return Indices of retained points.
   */
  @NonNull
  public static List<Integer> cropAroundPosition(@NonNull double[] lats, @NonNull double[] lons,
                                                 double centerLat, double centerLon,
                                                 double radiusDeg)
  {
    if (lats.length != lons.length)
      throw new IllegalArgumentException("lats and lons must have equal length");

    int n = lats.length;
    boolean[] keep = new boolean[n];

    double minLat = centerLat - radiusDeg;
    double maxLat = centerLat + radiusDeg;
    double minLon = centerLon - radiusDeg;
    double maxLon = centerLon + radiusDeg;

    for (int i = 0; i < n; i++)
    {
      if (lats[i] >= minLat && lats[i] <= maxLat && lons[i] >= minLon && lons[i] <= maxLon)
      {
        keep[i] = true;
        // Keep neighbors for connectivity.
        if (i > 0)
          keep[i - 1] = true;
        if (i < n - 1)
          keep[i + 1] = true;
      }
    }

    List<Integer> result = new ArrayList<>();
    for (int i = 0; i < n; i++)
    {
      if (keep[i])
        result.add(i);
    }
    return result;
  }
}
