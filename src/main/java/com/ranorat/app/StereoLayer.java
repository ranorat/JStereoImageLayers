package com.ranorat.app;

import java.awt.image.BufferedImage;

public class StereoLayer {

    private final int originalId;
    private BufferedImage leftImg;
    private BufferedImage rightImg;
    // 画像セット時に一度だけ代入する初期値（finalにはしない）
    private BufferedImage initialLeftImg;
    private BufferedImage initialRightImg;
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

    // 新規追加：D&Dなどで画像が決まったタイミングで呼び出す
    public void commitInitialImages() {
        this.initialLeftImg = this.leftImg;
        this.initialRightImg = this.rightImg;
    }

    public int getOriginalId() { return originalId; }
    public BufferedImage getLeftImg() { return leftImg; }
    public void setLeftImg(BufferedImage leftImg) {
        this.leftImg = leftImg;
    }
    public BufferedImage getRightImg() { return rightImg; }
    public void setRightImg(BufferedImage rightImg) {
        this.rightImg = rightImg;
    }
    public int getParallax() { return parallax; }
    public void setParallax(int parallax) { this.parallax = parallax; }
    public int getOffsetX() { return offsetX; }
    public void setOffsetX(int offsetX) { this.offsetX = offsetX; }
    public int getOffsetY() { return offsetY; }
    public void setOffsetY(int offsetY) { this.offsetY = offsetY; }

    public StereoLayer(int id, BufferedImage left, BufferedImage right) {
        this.originalId = id;
        this.leftImg = left;
        this.rightImg = right;
        // 初期状態として保存
        this.initialLeftImg = left;
        this.initialRightImg = right;
    }

    // 追加: 初期化処理
    public void resetToInitial() {
        this.leftImg = initialLeftImg;
        this.rightImg = initialRightImg;
        this.parallax = 0;
        this.offsetX = 0;
        this.offsetY = 0;
        this.visible = true;
    }

    // StereoLayer.java に追加
    // copy()メソッドも初期状態を考慮するように更新
    public StereoLayer copy() {
//        StereoLayer copy = new StereoLayer(this.originalId);
//        StereoLayer copy = new StereoLayer(this.originalId, this.initialLeftImg, this.initialRightImg);

        StereoLayer copy = new StereoLayer(this.originalId);
        // 初期状態の参照もコピーする
        copy.initialLeftImg = this.initialLeftImg;
        copy.initialRightImg = this.initialRightImg;
        // 現在の状態もコピーする

        copy.leftImg = this.leftImg;
        copy.rightImg = this.rightImg;
        copy.parallax = this.parallax;
        copy.offsetX = this.offsetX;
        copy.offsetY = this.offsetY;
        copy.visible = this.visible;
        return copy;
    }

}
