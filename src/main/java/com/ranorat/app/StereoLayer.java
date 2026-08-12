package com.ranorat.app;

import java.awt.image.BufferedImage;

public class StereoLayer {
    private final int originalId;
    private BufferedImage leftImg;
    private BufferedImage rightImg;
    private int parallax = 0;
    private int offsetX = 0;
    private int offsetY = 0;
    private boolean visible = true;

    public StereoLayer(int id) {
        this.originalId = id;
    }

    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    public int getOriginalId() { return originalId; }
    public BufferedImage getLeftImg() { return leftImg; }
    public void setLeftImg(BufferedImage leftImg) { this.leftImg = leftImg; }
    public BufferedImage getRightImg() { return rightImg; }
    public void setRightImg(BufferedImage rightImg) { this.rightImg = rightImg; }
    public int getParallax() { return parallax; }
    public void setParallax(int parallax) { this.parallax = parallax; }
    public int getOffsetX() { return offsetX; }
    public void setOffsetX(int offsetX) { this.offsetX = offsetX; }
    public int getOffsetY() { return offsetY; }
    public void setOffsetY(int offsetY) { this.offsetY = offsetY; }
}