package app.organicmaps.pebble;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class RouteSimplifierTest
{
  @Test
  public void testSimplifyTwoPoints()
  {
    double[] lats = {0.0, 1.0};
    double[] lons = {0.0, 1.0};
    List<Integer> result = RouteSimplifier.simplify(lats, lons, 0.1);
    assertEquals(2, result.size());
    assertEquals(0, (int) result.get(0));
    assertEquals(1, (int) result.get(1));
  }

  @Test
  public void testSimplifyOnePoint()
  {
    double[] lats = {0.0};
    double[] lons = {0.0};
    List<Integer> result = RouteSimplifier.simplify(lats, lons, 0.1);
    assertEquals(1, result.size());
  }

  @Test
  public void testSimplifyEmpty()
  {
    double[] lats = {};
    double[] lons = {};
    List<Integer> result = RouteSimplifier.simplify(lats, lons, 0.1);
    assertEquals(0, result.size());
  }

  @Test
  public void testSimplifyCollinearPoints()
  {
    // Points on a straight line should be reduced to just endpoints.
    double[] lats = {0.0, 0.5, 1.0, 1.5, 2.0};
    double[] lons = {0.0, 0.5, 1.0, 1.5, 2.0};
    List<Integer> result = RouteSimplifier.simplify(lats, lons, 0.01);
    assertEquals(2, result.size());
    assertEquals(0, (int) result.get(0));
    assertEquals(4, (int) result.get(1));
  }

  @Test
  public void testSimplifyRetainsSharpTurn()
  {
    // L-shaped path: the corner should be retained.
    double[] lats = {0.0, 0.0, 1.0};
    double[] lons = {0.0, 1.0, 1.0};
    List<Integer> result = RouteSimplifier.simplify(lats, lons, 0.01);
    assertEquals(3, result.size());
  }

  @Test
  public void testSimplifyReducesWithLargeEpsilon()
  {
    // With a large enough epsilon, even a zigzag should be flattened.
    double[] lats = {0.0, 0.1, 0.0, 0.1, 0.0};
    double[] lons = {0.0, 0.25, 0.5, 0.75, 1.0};
    List<Integer> smallEps = RouteSimplifier.simplify(lats, lons, 0.001);
    List<Integer> largeEps = RouteSimplifier.simplify(lats, lons, 1.0);
    assertTrue(largeEps.size() <= smallEps.size());
    assertEquals(2, largeEps.size()); // Only endpoints.
  }

  @Test
  public void testPerpendicularDistance()
  {
    // Point (0.5, 1.0) is at distance 1.0 from line (0,0)-(1,0).
    double dist = RouteSimplifier.perpendicularDistance(0.5, 1.0, 0.0, 0.0, 1.0, 0.0);
    assertEquals(1.0, dist, 1e-9);
  }

  @Test
  public void testPerpendicularDistanceEndpoint()
  {
    // Point beyond the segment should use distance to nearest endpoint.
    double dist = RouteSimplifier.perpendicularDistance(2.0, 0.0, 0.0, 0.0, 1.0, 0.0);
    assertEquals(1.0, dist, 1e-9);
  }

  @Test
  public void testCropAroundPositionAllInside()
  {
    double[] lats = {47.0, 47.001, 47.002};
    double[] lons = {8.0, 8.001, 8.002};
    List<Integer> result = RouteSimplifier.cropAroundPosition(lats, lons, 47.001, 8.001, 0.01);
    assertEquals(3, result.size());
  }

  @Test
  public void testCropAroundPositionPartiallyOutside()
  {
    double[] lats = {47.0, 47.05, 47.1, 47.15, 47.2};
    double[] lons = {8.0, 8.0, 8.0, 8.0, 8.0};
    // Radius 0.02 around 47.1: only 47.1 is inside, plus neighbors 47.05 and 47.15.
    List<Integer> result = RouteSimplifier.cropAroundPosition(lats, lons, 47.1, 8.0, 0.02);
    assertTrue(result.contains(1));  // 47.05 as neighbor
    assertTrue(result.contains(2));  // 47.1 inside
    assertTrue(result.contains(3));  // 47.15 as neighbor
  }

  @Test
  public void testCropAroundPositionNoneInside()
  {
    double[] lats = {47.0, 47.1, 47.2};
    double[] lons = {8.0, 8.0, 8.0};
    List<Integer> result = RouteSimplifier.cropAroundPosition(lats, lons, 50.0, 10.0, 0.01);
    assertEquals(0, result.size());
  }
}
