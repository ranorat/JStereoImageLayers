package com.ranorat.app;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import java.io.IOException;

public class StereoAdjusterGUI extends JFrame {
    // アプリケーションのバージョン定義
    public static final String VERSION = "v1.0.6";
    
    private final int layerCount;
    private final List<StereoLayer> layers = new ArrayList<>();
    private final StereoCanvasPanel displayPanel;
    private StereoControlDialog controlDialog;

    public StereoAdjusterGUI(int numSets) {
        this.layerCount = Math.max(3, Math.min(10, numSets));

        // タイトルバーにバージョンとセット数を付加
        setTitle("ステレオ画像レイヤーズ (表示ウィンドウ) - セット数: " + layerCount);
        setSize(1200, 800);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocation(50, 50);
        setLayout(new BorderLayout());

        // 各レイヤーのデータ初期化
        for (int i = 0; i < layerCount; i++) {
            StereoLayer layer = new StereoLayer(i);
            createDefaultPlaceholder(layer, i);
            layers.add(layer);
        }

        // 分離した描画キャンバスクラス（StereoCanvasPanel）を生成して配置
        displayPanel = new StereoCanvasPanel(layers);
        add(displayPanel, BorderLayout.CENTER);

        // 表示エリア全体のD&Dはセット1(インデックス0)に割り当て
        StereoDragAndDropHandler.attach(displayPanel, layers.get(0), this, () -> {
            displayPanel.repaint();
            if (controlDialog != null) {
                controlDialog.refreshControlPanel();
            }
        });

        // コントロールダイアログ（別ウィンドウ）を生成して表示
        SwingUtilities.invokeLater(() -> {
            controlDialog = new StereoControlDialog(this, layers, displayPanel::repaint);
            controlDialog.setVisible(true);
        });
    }

    // 初期画像・透明プレースホルダー画像の生成（JARリソース対応）
    private void createDefaultPlaceholder(StereoLayer layer, int index) {
        int defaultW = 480;
        int defaultH = 480;

        if (index == 0) {
            BufferedImage imgL = null;
            BufferedImage imgR = null;

            // JAR内のリソースからストリーム経由で安全に読み込み
            try (java.io.InputStream streamL = getClass().getResourceAsStream("/resources/images/image1.png");
                 java.io.InputStream streamR = getClass().getResourceAsStream("/resources/images/image2.png")) {
                if (streamL != null) imgL = ImageIO.read(streamL);
                if (streamR != null) imgR = ImageIO.read(streamR);
            } catch (IOException e) {
                System.err.println("初期画像の読み込みに失敗しました: " + e.getMessage());
            }

            // 画像が見つからない場合やテスト環境にない場合の安全対策（フォールバック）
            if (imgL == null) imgL = new BufferedImage(defaultW, defaultH, BufferedImage.TYPE_INT_ARGB);
            if (imgR == null) imgR = new BufferedImage(defaultW, defaultH, BufferedImage.TYPE_INT_ARGB);

            layer.setLeftImg(imgL);
            layer.setRightImg(imgR);
        } else {
            // 残りの奥の奥行レイヤーセットはすべて480x480の100%透明画像
            BufferedImage transparentL = new BufferedImage(defaultW, defaultH, BufferedImage.TYPE_INT_ARGB);
            BufferedImage transparentR = new BufferedImage(defaultW, defaultH, BufferedImage.TYPE_INT_ARGB);
            layer.setLeftImg(transparentL);
            layer.setRightImg(transparentR);
        }
    }

    // 起動メインエントリ
    public static void main(String[] args) {
        int sets = 3; // 引数がない場合の初期デフォルト値
        if (args.length > 0) {
            try {
                // 配列の添字エラーを修正した正しい記述
                sets = Integer.parseInt(args[0]); 
            } catch (NumberFormatException e) {
                System.out.println("引数は数値で指定してください。デフォルトの3セットで起動します。");
            }
        }
        final int finalSets = sets;
        SwingUtilities.invokeLater(() -> new StereoAdjusterGUI(finalSets).setVisible(true));
    }
}
