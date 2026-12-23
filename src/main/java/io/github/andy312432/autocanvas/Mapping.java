package io.github.andy312432.autocanvas;

/** Pixel mapping shared by the renderer and Android Auto gesture callbacks. */
final class Mapping {
  final int width, height;
  final float scale, left, top, right, bottom;

  Mapping(int x, int y, int w, int h, int sourceW, int sourceH) {
    if (w <= 0 || h <= 0 || sourceW <= 0 || sourceH <= 0) throw new IllegalArgumentException();
    width = sourceW;
    height = sourceH;
    scale = Math.min(w / (float) width, h / (float) height);
    left = x + (w - width * scale) / 2;
    top = y + (h - height * scale) / 2;
    right = left + width * scale;
    bottom = top + height * scale;
  }

  boolean contains(float x, float y) {
    return x >= left && y >= top && x < right && y < bottom;
  }

  float x(float v) {
    return Math.min(width - 1, (v - left) / scale);
  }

  float y(float v) {
    return Math.min(height - 1, (v - top) / scale);
  }

  static final int TAP = 1, SWIPE = 2, ZOOM = 3, BACK = 4;

  static boolean valid(int type, float a, float b, float factor, int w, int h) {
    if (!Float.isFinite(a) || !Float.isFinite(b) || !Float.isFinite(factor)) return false;
    if (type == BACK) return true;
    if (type == SWIPE) return Math.abs(a) <= w && Math.abs(b) <= h;
    return (type == TAP || type == ZOOM && factor >= 0.5f && factor <= 2f)
        && a >= 0
        && a < w
        && b >= 0
        && b < h;
  }
}
