package android.graphics;
public class Bitmap {
    public enum Config { ARGB_8888 }
    final java.awt.image.BufferedImage img;
    public Bitmap(java.awt.image.BufferedImage i) { img = i; }
    public static Bitmap createBitmap(int w, int h, Config c) { return new Bitmap(new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB)); }
    public static Bitmap createBitmap(int[] px, int w, int h, Config c) { Bitmap b = createBitmap(w, h, c); b.img.setRGB(0, 0, w, h, px, 0, w); return b; }
    public void getPixels(int[] px, int off, int stride, int x, int y, int w, int h) { img.getRGB(x, y, w, h, px, off, stride); }
    public static final int DENSITY_NONE = 0;
    public void setDensity(int d) { }
    public int getWidth() { return img.getWidth(); }
    public int getHeight() { return img.getHeight(); }
}
