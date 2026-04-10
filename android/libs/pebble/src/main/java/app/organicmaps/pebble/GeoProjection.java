package app.organicmaps.pebble;

import androidx.annotation.NonNull;

/**
 * Projects geographic coordinates (lat/lon) to pixel coordinates
 * for display on a Pebble watch screen.
 */
public final class GeoProjection
{
  // Use a viewport that fits all Pebble models (144x168 classic, 180x180 round).
  static final int VIEWPORT_W = 130;
  static final int VIEWPORT_H = 130;
  static final int PADDING = 7;

  private GeoProjection() {}

  /**
   * Result of projecting geographic coordinates to screen pixels.
   */
  public static final class Result
  {
    @NonNull
    public final short[] screenX;
    @NonNull
    public final short[] screenY;
    public final short posX;
    public final short posY;

    Result(@NonNull short[] screenX, @NonNull short[] screenY, short posX, short posY)
    {
      this.screenX = screenX;
      this.screenY = screenY;
      this.posX = posX;
      this.posY = posY;
    }
  }

  /**
   * Projects lat/lon points and a current position onto a pixel viewport.
   * Uses equirectangular projection with uniform scaling and aspect ratio preservation.
   *
   * @param lats       Latitude array of route points.
   * @param lons       Longitude array of route points.
   * @param currentLat Current position latitude.
   * @param currentLon Current position longitude.
   * @param screenW    Screen width in pixels (e.g. 144).
   * @param screenH    Screen height in pixels (e.g. 168).
   * @return Projected pixel coordinates.
   */
  @NonNull
  public static Result project(@NonNull double[] lats, @NonNull double[] lons,
                               double currentLat, double currentLon,
                               int screenW, int screenH)
  {
    if (lats.length != lons.length)
      throw new IllegalArgumentException("lats and lons must have equal length");

    int n = lats.length;

    // Find bounding box including current position.
    double minLat = currentLat, maxLat = currentLat;
    double minLon = currentLon, maxLon = currentLon;
    for (int i = 0; i < n; i++)
    {
      minLat = Math.min(minLat, lats[i]);
      maxLat = Math.max(maxLat, lats[i]);
      minLon = Math.min(minLon, lons[i]);
      maxLon = Math.max(maxLon, lons[i]);
    }

    // Equirectangular projection: scale longitude by cos(center latitude).
    double centerLat = (minLat + maxLat) / 2.0;
    double cosLat = Math.cos(Math.toRadians(centerLat));

    double spanX = (maxLon - minLon) * cosLat;
    double spanY = maxLat - minLat;

    // Ensure non-zero span.
    if (spanX < 1e-9 && spanY < 1e-9)
    {
      spanX = 1e-5;
      spanY = 1e-5;
    }

    int usableW = screenW - 2 * PADDING;
    int usableH = screenH - 2 * PADDING;

    // Uniform scale preserving aspect ratio.
    double scale;
    if (spanX / usableW > spanY / usableH)
      scale = usableW / spanX;
    else
      scale = usableH / spanY;

    double offsetX = PADDING + (usableW - spanX * scale) / 2.0;
    double offsetY = PADDING + (usableH - spanY * scale) / 2.0;

    short[] sx = new short[n];
    short[] sy = new short[n];
    for (int i = 0; i < n; i++)
    {
      sx[i] = (short) Math.round(offsetX + (lons[i] - minLon) * cosLat * scale);
      // Flip Y: screen Y increases downward, lat increases upward.
      sy[i] = (short) Math.round(offsetY + (maxLat - lats[i]) * scale);
    }

    short posX = (short) Math.round(offsetX + (currentLon - minLon) * cosLat * scale);
    short posY = (short) Math.round(offsetY + (maxLat - currentLat) * scale);

    return new Result(sx, sy, posX, posY);
  }
}
