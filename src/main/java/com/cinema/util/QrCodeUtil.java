package com.cinema.util;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.image.Image;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

/** Generates QR code images (PNG bytes, BufferedImage, and JavaFX Image) using ZXing. */
public final class QrCodeUtil {
    private QrCodeUtil() {}

    public static BufferedImage toBufferedImage(String content, int size) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 1);
            BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints);
            return MatrixToImageWriter.toBufferedImage(matrix);
        } catch (WriterException e) {
            throw new CinemaException("Không thể tạo mã QR: " + e.getMessage(), e);
        }
    }

    public static byte[] toPngBytes(String content, int size) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(toBufferedImage(content, size), "PNG", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new CinemaException("Không thể xuất ảnh QR: " + e.getMessage(), e);
        }
    }

    public static Image toFxImage(String content, int size) {
        return SwingFXUtils.toFXImage(toBufferedImage(content, size), null);
    }
}
