package com.ranorat.app;

import javax.swing.*;
import java.awt.*;
import java.util.List;

public class StereoCanvasPanel extends JPanel {
    private final List<StereoLayer> layers;

    public StereoCanvasPanel(List<StereoLayer> layers) {
        this.layers = layers;
        setBackground(new Color(25, 25, 25));
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2d = (Graphics2D) g;
        
        int panelW = getWidth();
        int panelH = getHeight();
        if (panelW <= 0 || panelH <= 0) return;

        int midX = panelW / 2;

        // 1. 各レイヤーの基準中心サイズ算出 (表示対象のみ)
        int maxImageW = 1, maxImageH = 1;
        for (StereoLayer layer : layers) {
            if (!layer.isVisible()) continue;

            if (layer.getLeftImg() != null) {
                maxImageW = Math.max(maxImageW, layer.getLeftImg().getWidth());
                maxImageH = Math.max(maxImageH, layer.getLeftImg().getHeight());
            }
            if (layer.getRightImg() != null) {
                maxImageW = Math.max(maxImageW, layer.getRightImg().getWidth());
                maxImageH = Math.max(maxImageH, layer.getRightImg().getHeight());
            }
        }

        int cx = maxImageW / 2;
        int cy = maxImageH / 2;

        // 2. 視差および位置調整(X/Y)も含めた全体の描画可視ワーク領域を算出 (表示対象のみ)
        int minWorkX = 0, maxWorkX = maxImageW;
        int minWorkY = 0, maxWorkY = maxImageH;

        for (StereoLayer layer : layers) {
            if (!layer.isVisible()) continue;

            // 左画像
            if (layer.getLeftImg() != null) {
                int iw = layer.getLeftImg().getWidth(), ih = layer.getLeftImg().getHeight();
                int x1 = cx - (iw / 2) + layer.getOffsetX();
                int x2 = x1 + iw;
                int y1 = cy - (ih / 2) + layer.getOffsetY();
                int y2 = y1 + ih;

                minWorkX = Math.min(minWorkX, x1);
                maxWorkX = Math.max(maxWorkX, x2);
                minWorkY = Math.min(minWorkY, y1);
                maxWorkY = Math.max(maxWorkY, y2);
            }
            // 右画像
            if (layer.getRightImg() != null) {
                int iw = layer.getRightImg().getWidth(), ih = layer.getRightImg().getHeight();
                int x1 = cx - (iw / 2) + layer.getParallax() + layer.getOffsetX();
                int x2 = x1 + iw;
                int y1 = cy - (ih / 2) + layer.getOffsetY();
                int y2 = y1 + ih;

                minWorkX = Math.min(minWorkX, x1);
                maxWorkX = Math.max(maxWorkX, x2);
                minWorkY = Math.min(minWorkY, y1);
                maxWorkY = Math.max(maxWorkY, y2);
            }
        }

        int totalWorkW = maxWorkX - minWorkX;
        int totalWorkH = maxWorkY - minWorkY;

        // 3. フィットスケール計算 (縦横ともに領域内に収まるよう自動スケーリング)
        double scale = Math.min((double)(midX - 20) / totalWorkW, (double)(panelH - 80) / totalWorkH);
        int finalDrawW = (int) (totalWorkW * scale);
        int finalDrawH = (int) (totalWorkH * scale);
        
        int leftAreaOffsetX = midX - finalDrawW;
        int rightAreaOffsetX = midX;
        int offsetY = (panelH - finalDrawH) / 2 + 12;

        Composite originalComposite = g2d.getComposite();

        // 左画像描画（背面から）
        for (int i = layers.size() - 1; i >= 0; i--) {
            StereoLayer layer = layers.get(i);
            if (!layer.isVisible()) continue;

            if (layer.getLeftImg() != null) {
                g2d.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 1.0f));
                int iw = layer.getLeftImg().getWidth(), ih = layer.getLeftImg().getHeight();
                int lx = leftAreaOffsetX + (int) ((cx - (iw / 2) + layer.getOffsetX() - minWorkX) * scale);
                int ly = offsetY + (int) ((cy - (ih / 2) + layer.getOffsetY() - minWorkY) * scale);
                g2d.drawImage(layer.getLeftImg(), lx, ly, (int)(iw * scale), (int)(ih * scale), null);
            }
        }

        // 右画像描画（背面から）
        for (int i = layers.size() - 1; i >= 0; i--) {
            StereoLayer layer = layers.get(i);
            if (!layer.isVisible()) continue;

            if (layer.getRightImg() != null) {
                g2d.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 1.0f));
                int iw = layer.getRightImg().getWidth(), ih = layer.getRightImg().getHeight();
                int rx = rightAreaOffsetX + (int) ((cx - (iw / 2) + layer.getParallax() + layer.getOffsetX() - minWorkX) * scale);
                int ry = offsetY + (int) ((cy - (ih / 2) + layer.getOffsetY() - minWorkY) * scale);
                g2d.drawImage(layer.getRightImg(), rx, ry, (int)(iw * scale), (int)(ih * scale), null);
            }
        }

        g2d.setComposite(originalComposite);

        // ガイド枠 (全体フィット領域の外枠)
        g2d.setColor(new Color(100, 100, 100, 100));
        g2d.drawRect(leftAreaOffsetX, offsetY, finalDrawW, finalDrawH);
        g2d.drawRect(rightAreaOffsetX, offsetY, finalDrawW, finalDrawH);

        // 明るいグレーの補助線帯
        int bandY = offsetY - 24;
        g2d.setColor(new Color(200, 200, 200));
        g2d.fillRect(leftAreaOffsetX, bandY, finalDrawW * 2, 24);

        // 二重補助点
        drawStereoDot(g2d, leftAreaOffsetX + finalDrawW / 2, bandY + 12);
        drawStereoDot(g2d, rightAreaOffsetX + finalDrawW / 2, bandY + 12);

        // 中央結合境界線
        g2d.setColor(new Color(50, 50, 50, 180));
        g2d.drawLine(midX, bandY, midX, offsetY + finalDrawH);
    }

    private void drawStereoDot(Graphics2D g2d, int cx, int cy) {
        g2d.setColor(Color.BLACK); g2d.fillOval(cx - 6, cy - 6, 12, 12);
        g2d.setColor(Color.WHITE); g2d.fillOval(cx - 3, cy - 3, 6, 6);
    }
}
