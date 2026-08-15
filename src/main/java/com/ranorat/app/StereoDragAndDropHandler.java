package com.ranorat.app;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;

public class StereoDragAndDropHandler {
    public static void attach(Component component, StereoLayer targetLayer, JFrame parentFrame, Runnable onUpdate) {
        new DropTarget(component, DnDConstants.ACTION_COPY, new DropTargetListener() {
            @Override public void dragEnter(DropTargetDragEvent dtde) {}
            @Override public void dragOver(DropTargetDragEvent dtde) {}
            @Override public void dropActionChanged(DropTargetDragEvent dtde) {}
            @Override public void dragExit(DropTargetEvent dte) {}

            @Override
            public void drop(DropTargetDropEvent dtde) {
                try {
                    if (dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                        dtde.acceptDrop(DnDConstants.ACTION_COPY);
                        Transferable transferable = dtde.getTransferable();
                        @SuppressWarnings("unchecked")
                        List<File> fileList = (List<File>) transferable.getTransferData(DataFlavor.javaFileListFlavor);
                        
                        if (fileList != null && !fileList.isEmpty()) {
                            boolean sizeMismatch = false;

                            if (fileList.size() >= 2) {
                                BufferedImage left = ImageIO.read(fileList.get(0));
                                BufferedImage right = ImageIO.read(fileList.get(1));
                                if (left != null && right != null) {
                                    if (left.getWidth() != right.getWidth() || left.getHeight() != right.getHeight()) {
                                        sizeMismatch = true;
                                    }
                                    targetLayer.setLeftImg(left);
                                    targetLayer.setRightImg(right);
                                }
                            } else {
                                BufferedImage img = ImageIO.read(fileList.get(0));
                                if (img != null) {
                                    String[] options = {"左画像に適用", "右画像に適用", "左右両方に適用"};
                                    int choice = JOptionPane.showOptionDialog(
                                            parentFrame, "ドロップされた画像をどちらに割り当てますか？", "画像の割り当て確認",
                                            JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options);
                                    
                                    if (choice == 0) {
                                        targetLayer.setLeftImg(img);
                                        if (targetLayer.getRightImg() != null && (img.getWidth() != targetLayer.getRightImg().getWidth() || img.getHeight() != targetLayer.getRightImg().getHeight())) sizeMismatch = true;
                                    } else if (choice == 1) {
                                        targetLayer.setRightImg(img);
                                        if (targetLayer.getLeftImg() != null && (img.getWidth() != targetLayer.getLeftImg().getWidth() || img.getHeight() != targetLayer.getLeftImg().getHeight())) sizeMismatch = true;
                                    } else if (choice == 2) {
                                        targetLayer.setLeftImg(img);
                                        BufferedImage copyImg = new BufferedImage(img.getWidth(), img.getHeight(), img.getType() == 0 ? BufferedImage.TYPE_INT_ARGB : img.getType());
                                        Graphics2D g = copyImg.createGraphics(); g.drawImage(img, 0, 0, null); g.dispose();
                                        targetLayer.setRightImg(copyImg);
                                    }
                                }
                            }

                            // --- 変更点: 初期状態をここで確定させる ---
                            targetLayer.commitInitialImages();
                            // ------------------------------------------

                            if (sizeMismatch) {
                                int lw = targetLayer.getLeftImg() != null ? targetLayer.getLeftImg().getWidth() : 0;
                                int lh = targetLayer.getLeftImg() != null ? targetLayer.getLeftImg().getHeight() : 0;
                                int rw = targetLayer.getRightImg() != null ? targetLayer.getRightImg().getWidth() : 0;
                                int rh = targetLayer.getRightImg() != null ? targetLayer.getRightImg().getHeight() : 0;
                                JOptionPane.showMessageDialog(parentFrame, "?? 警告: 左右の画像の解像度が一致していません！\n\n左: " + lw + "x" + lh + " px\n右: " + rw + "x" + rh + " px", "解像度不一致の警告", JOptionPane.WARNING_MESSAGE);
                            }
                            onUpdate.run();
                        }
                        dtde.dropComplete(true);
                    } else { dtde.rejectDrop(); }
                } catch (IOException | UnsupportedFlavorException ex) { ex.printStackTrace(); dtde.dropComplete(false); }
            }
        });
    }
}
