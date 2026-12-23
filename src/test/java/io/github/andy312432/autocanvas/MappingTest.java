package io.github.andy312432.autocanvas;

import static org.junit.Assert.*;

import org.junit.Test;

public class MappingTest {
  @Test
  public void dashboardCoordinates() {
    Mapping m = new Mapping(96, 92, 764, 620, 764, 620);
    assertEquals(382, m.x(478), .01f);
    assertEquals(310, m.y(402), .01f);
    assertFalse(m.contains(860, 402));
    assertFalse(m.contains(102, 712));
  }

  @Test
  public void portraitCard() {
    Mapping m = new Mapping(868, 20, 404, 680, 404, 680);
    assertTrue(m.contains(868, 20));
    assertEquals(202, m.x(1070), .001);
    assertFalse(m.contains(867, 30));
    assertFalse(m.contains(1272, 700));
  }

  @Test
  public void letterboxIsInert() {
    Mapping m = new Mapping(0, 0, 800, 600, 1280, 720);
    assertFalse(m.contains(400, 74));
    assertFalse(m.contains(400, 525));
    assertTrue(m.contains(400, 75));
    assertEquals(640, m.x(400), .001);
    assertEquals(360, m.y(300), .001);
  }

  @Test
  public void pillarboxIsInert() {
    Mapping m = new Mapping(0, 0, 1280, 720, 360, 720);
    assertFalse(m.contains(459, 0));
    assertTrue(m.contains(460, 0));
    assertFalse(m.contains(820, 0));
    assertFalse(m.contains(Float.NaN, 4));
  }

  @Test
  public void rejectInvalidGesture() {
    assertFalse(Mapping.valid(999, 0, 0, 1, 100, 100));
    assertFalse(Mapping.valid(Mapping.TAP, 100, 30, 1, 100, 100));
    assertFalse(Mapping.valid(Mapping.ZOOM, 12, 2, Float.NaN, 100, 100));
    assertFalse(Mapping.valid(Mapping.ZOOM, 12, 2, 9, 100, 100));
    assertFalse(Mapping.valid(Mapping.SWIPE, -101, 22, 0, 100, 100));
    assertTrue(Mapping.valid(Mapping.SWIPE, -30, 45, 0, 100, 100));
  }

  @Test(expected = IllegalArgumentException.class)
  public void invalidSurface() {
    new Mapping(0, 0, 0, 100, 500, 300);
  }
}
