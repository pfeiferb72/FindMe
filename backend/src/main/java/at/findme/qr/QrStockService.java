package at.findme.qr;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.crypto.Tokens;
import at.findme.common.error.ApiException;
import at.findme.item.ItemType;

/**
 * Generierung von QR-Codes auf Vorrat (Kap. 7.2). Zu jedem Code wird ein separater
 * Aktivierungsschlüssel erzeugt; gespeichert wird nur dessen Hash. Die Schlüssel sind daher
 * ausschließlich in der einmalig erzeugten ZIP-Datei enthalten.
 */
@Service
public class QrStockService {

    public static final int MAX_BATCH = 1000;

    public record Batch(long batchId, int quantity, byte[] zip) {
    }

    private final QrCodeRepository codes;
    private final QrService qr;
    private final LabelPdfService pdf;
    private final JdbcTemplate jdbc;

    public QrStockService(QrCodeRepository codes, QrService qr, LabelPdfService pdf, JdbcTemplate jdbc) {
        this.codes = codes;
        this.qr = qr;
        this.pdf = pdf;
        this.jdbc = jdbc;
    }

    @Transactional
    public Batch generate(long actorId, int quantity, ItemType type, String note, LabelSize size, String language) {
        if (quantity < 1 || quantity > MAX_BATCH) {
            throw ApiException.badRequest("INVALID_QUANTITY", "Anzahl muss zwischen 1 und " + MAX_BATCH + " liegen");
        }
        Long batchId = jdbc.queryForObject(
                "insert into qr_stock_batches (created_by, quantity, item_type, note) values (?, ?, ?, ?) returning id",
                Long.class, actorId, quantity, type.name(), note);
        if (batchId == null) {
            throw new IllegalStateException("Charge konnte nicht angelegt werden");
        }
        StringBuilder csv = new StringBuilder("﻿nummer;kennung;url;aktivierungsschluessel;typ\n");
        List<LabelPdfService.LabelSpec> labels = new ArrayList<>(quantity);
        for (int i = 0; i < quantity; i++) {
            QrCode code = codes.save(QrCode.stock(qr.newToken(), batchId, type));
            String key = Tokens.activationKey();
            jdbc.update("insert into activation_codes (qr_code_id, code_hash) values (?, ?)", code.getId(),
                    Tokens.sha256Hex(Tokens.normalizeActivationKey(key)));
            String url = qr.url(code);
            csv.append(code.getId()).append(';').append(code.getToken()).append(';').append(url).append(';')
                    .append(key).append(';').append(type.name()).append('\n');
            labels.add(new LabelPdfService.LabelSpec(url, type, null, language, "Nr. " + code.getId()));
        }
        byte[] stickers = pdf.sheet(labels, size);
        return new Batch(batchId, quantity, zip(batchId, stickers, csv.toString()));
    }

    private static byte[] zip(long batchId, byte[] stickers, String csv) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bos)) {
            zip.putNextEntry(new ZipEntry("findme-charge-" + batchId + "-aufkleber.pdf"));
            zip.write(stickers);
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("findme-charge-" + batchId + "-aktivierungsschluessel.csv"));
            zip.write(csv.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("LIESMICH.txt"));
            zip.write(("Charge " + batchId + "\n\nDie Aktivierungsschlüssel sind nur in dieser Datei enthalten und können nicht "
                    + "erneut erzeugt werden. Bitte sicher aufbewahren und getrennt vom Aufkleber an Kundinnen und Kunden "
                    + "ausliefern (z. B. auf der Rückseite der Verpackung).\n").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bos.toByteArray();
    }
}
