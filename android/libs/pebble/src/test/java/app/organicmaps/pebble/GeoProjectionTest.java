package app.organicmaps.pebble;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GeoProjectionTest
{
  @Test
  public void testProjectSinglePoint()
  {
    double[] lats = {47.0};
    double[] lons = {8.0};
    GeoProjection.Result result = GeoProjection.project(lats, lons, 47.0, 8.0, 144, 168);
    // Single point at same location as current pos — all should map to center of viewport.
    assertEquals(result.screenX[0], result.posX);
    assertEquals(result.screenY[0], result.posY);
  }

  @Test
  public void testProjectPreservesOrder()
  {
    // Horizontal line going east: projected X should increase.
    double[] lats = {47.0, 47.0, 47.0};
    double[] lons = {8.0, 8.01, 8.02};
    GeoProjection.Result result = GeoProjection.project(lats, lons, 47.0, 8.01, 144, 168);
    assertTrue(result.screenX[0] < result.screenX[1]);
    assertTrue(result.screenX[1] < result.screenX[2]);
    // Same latitude means same Y.
    assertEquals(result.screenY[0], result.screenY[1]);
    assertEquals(result.screenY[1], result.screenY[2]);
  }

  @Test
  public void testProjectYFlipped()
  {
    // Higher latitude should have smaller Y (screen Y is top-down).
    double[] lats = {47.0, 47.01};
    double[] lons = {8.0, 8.0};
    GeoProjection.Result result = GeoProjection.project(lats, lons, 47.005, 8.0, 144, 168);
    assertTrue("Higher lat should have smaller screen Y",
               result.screenY[1] < result.screenY[0]);
  }

  @Test
  public void testProjectFitsInScreen()
  {
    double[] lats = {47.0, 47.1, 47.05, 47.02};
    double[] lons = {8.0, 8.1, 8.05, 8.08};
    GeoProjection.Result result = GeoProjection.project(lats, lons, 47.05, 8.05, 144, 168);

    for (int i = 0; i < result.screenX.length; i++)
    {
      assertTrue("X should be >= 0: " + result.screenX[i], result.screenX[i] >= 0);
      assertTrue("X should be < 144: " + result.screenX[i], result.screenX[i] < 144);
      assertTrue("Y should be >= 0: " + result.screenY[i], result.screenY[i] >= 0);
      assertTrue("Y should be < 168: " + result.screenY[i], result.screenY[i] < 168);
    }

    assertTrue("posX should be >= 0", result.posX >= 0);
    assertTrue("posX should be < 144", result.posX < 144);
    assertTrue("posY should be >= 0", result.posY >= 0);
    assertTrue("posY should be < 168", result.posY < 168);
  }

  @Test
  public void testProjectAspectRatio()
  {
    // A square area in lat/lon should produce roughly square output (accounting for cos(lat)).
    double[] lats = {0.0, 0.01, 0.0, 0.01};
    double[] lons = {0.0, 0.0, 0.01, 0.01};
    GeoProjection.Result result = GeoProjection.project(lats, lons, 0.005, 0.005, 200, 200);

    int spanX = Math.abs(result.screenX[2] - result.screenX[0]);
    int spanY = Math.abs(result.screenY[1] - result.screenY[0]);
    // At equator cos(lat) ~= 1, so spans should be roughly equal.
    assertTrue("Aspect ratio should be roughly preserved",
               Math.abs(spanX - spanY) <= 2);
  }
}
