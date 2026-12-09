package br.edu.unisc.ppa;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.WriterException;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;

final class DemoDocuments {
    private DemoDocuments() {}

    static byte[] pdf(String title, List<String> lines) {
        var buffer = new ByteArrayOutputStream();
        var document = new Document(PageSize.A4, 52, 52, 58, 58);
        try {
            PdfWriter.getInstance(document, buffer);
            document.addTitle(title);
            document.open();
            document.add(new Paragraph("Programa de Preservação Ambiental • Santa Cruz do Sul"));
            document.add(new Paragraph(title, new Font(Font.HELVETICA, 21, Font.BOLD)));
            document.add(new Paragraph("Ambiente acadêmico. Pagamento e valores simulados."));
            document.add(new Paragraph(" "));
            for (String line : lines) document.add(new Paragraph(line));
            document.close();
            return buffer.toByteArray();
        } catch (DocumentException e) {
            throw new IllegalStateException(e);
        }
    }

    static byte[] qr(String code) {
        try {
            var matrix = new MultiFormatWriter().encode(code, BarcodeFormat.QR_CODE, 220, 220);
            var image = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
            for (int y = 0; y < matrix.getHeight(); y++) {
                for (int x = 0; x < matrix.getWidth(); x++) {
                    image.setRGB(x, y, matrix.get(x, y) ? 0x000000 : 0xffffff);
                }
            }
            var buffer = new ByteArrayOutputStream();
            ImageIO.write(image, "png", buffer);
            return buffer.toByteArray();
        } catch (IOException | WriterException e) {
            throw new IllegalStateException(e);
        }
    }
}
