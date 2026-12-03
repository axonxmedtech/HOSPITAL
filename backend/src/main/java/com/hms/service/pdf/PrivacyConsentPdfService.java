package com.hms.service.pdf;

import com.hms.entity.Patient;
import com.hms.entity.PatientPrivacyNotice;
import com.hms.service.hospital.privacy.PatientNoticeService;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Printable patient privacy notice followed by a consent slip with signature lines, in the language
 * the notice was given in (Hindi / Marathi use the embedded Devanagari font). Nothing here is
 * stored: the printout is the paper the patient or guardian signs.
 */
@Service
public class PrivacyConsentPdfService {

    private static final String SIGN_LINE = ": ______________________________";

    private static final Font EN_TEXT = FontFactory.getFont(FontFactory.HELVETICA, 10, Font.NORMAL, Color.BLACK);
    private static final Font EN_BOLD = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, Font.BOLD, Color.BLACK);

    public byte[] noticeAndSlip(PatientPrivacyNotice notice, Patient patient, String language) {
        String lang = PatientNoticeService.LANGUAGES.contains(language) ? language : "EN";
        boolean devanagari = !"EN".equals(lang) && PdfLayoutHelper.UNICODE_BASE_FONT != null;
        Font text = devanagari ? new Font(PdfLayoutHelper.UNICODE_BASE_FONT, 10) : EN_TEXT;
        Font bold = devanagari ? new Font(PdfLayoutHelper.UNICODE_BASE_FONT, 11, Font.BOLD) : EN_BOLD;
        String body = devanagari ? PatientNoticeService.text(notice, lang) : notice.getContentEn();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 48, 48, 48, 48);
        PdfWriter.getInstance(doc, out);
        doc.open();
        for (String para : body.split("\n")) {
            Paragraph p = new Paragraph(para.isBlank() ? " " : para, text);
            p.setSpacingAfter(2);
            doc.add(p);
        }
        Paragraph ver = new Paragraph("Notice version " + notice.getVersion(), EN_TEXT);
        ver.setAlignment(Element.ALIGN_RIGHT);
        doc.add(ver);

        doc.newPage();
        Paragraph title = new Paragraph(slipTitle(lang), bold);
        title.setAlignment(Element.ALIGN_CENTER);
        title.setSpacingAfter(12);
        doc.add(title);
        String dob = patient.getDateOfBirth() == null ? "" : patient.getDateOfBirth().format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
        doc.add(new Paragraph(label(lang, "patient") + ": " + patient.getName()
                + "    ID: " + (patient.getCustomId() == null ? "" : patient.getCustomId())
                + "    " + label(lang, "dob") + ": " + dob, text));
        doc.add(new Paragraph(" ", text));
        doc.add(new Paragraph(statement(lang), text));
        doc.add(new Paragraph(" ", text));
        doc.add(new Paragraph(label(lang, "sign") + SIGN_LINE, text));
        doc.add(new Paragraph(label(lang, "guardian") + SIGN_LINE, text));
        doc.add(new Paragraph(label(lang, "staff") + SIGN_LINE, text));
        doc.add(new Paragraph(label(lang, "date") + ": " + LocalDate.now(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd-MM-yyyy")), text));
        Paragraph ref = new Paragraph("Notice v" + notice.getVersion() + " · " + abbreviate(notice.getContentHash()), EN_TEXT);
        ref.setSpacingBefore(18);
        doc.add(ref);
        doc.close();
        return out.toByteArray();
    }

    private static String abbreviate(String hash) {
        return hash == null ? "" : "ref " + hash.substring(0, Math.min(12, hash.length()));
    }

    static String slipTitle(String lang) {
        return switch (lang) {
            case "HI" -> "डेटा उपयोग के लिए सहमति";
            case "MR" -> "डेटा वापरासाठी संमती";
            default -> "CONSENT TO USE OF PERSONAL DATA";
        };
    }

    static String statement(String lang) {
        return switch (lang) {
            case "HI" -> "मैंने ऊपर दी गई गोपनीयता सूचना पढ़ ली है / मुझे समझा दी गई है। मैं अपने उपचार और "
                    + "उसमें बताए गए उद्देश्यों के लिए अपने व्यक्तिगत और स्वास्थ्य डेटा के उपयोग के लिए सहमति देता/देती हूँ। "
                    + "मैं जानता/जानती हूँ कि मैं कभी भी अपनी सहमति वापस ले सकता/सकती हूँ।";
            case "MR" -> "वरील गोपनीयता सूचना मी वाचली आहे / मला समजावून सांगितली आहे. माझ्या उपचारांसाठी आणि "
                    + "त्यात नमूद केलेल्या उद्देशांसाठी माझा वैयक्तिक व आरोग्य डेटा वापरण्यास मी संमती देतो/देते. "
                    + "मी कधीही माझी संमती मागे घेऊ शकतो/शकते हे मला माहीत आहे.";
            default -> "I have read, or have had explained to me, the privacy notice above. I consent to the use "
                    + "of my personal and health data for my treatment and the purposes it describes. I know I "
                    + "can withdraw my consent at any time.";
        };
    }

    static String label(String lang, String key) {
        return switch (lang + ":" + key) {
            case "HI:patient" -> "मरीज़";
            case "HI:dob" -> "जन्म तिथि";
            case "HI:sign" -> "मरीज़ के हस्ताक्षर";
            case "HI:guardian" -> "अभिभावक के हस्ताक्षर, नाम और संबंध (18 वर्ष से कम आयु होने पर)";
            case "HI:staff" -> "कर्मचारी के हस्ताक्षर";
            case "HI:date" -> "दिनांक";
            case "MR:patient" -> "रुग्ण";
            case "MR:dob" -> "जन्मतारीख";
            case "MR:sign" -> "रुग्णाची स्वाक्षरी";
            case "MR:guardian" -> "पालकाची स्वाक्षरी, नाव व नाते (18 वर्षांखालील असल्यास)";
            case "MR:staff" -> "कर्मचाऱ्याची स्वाक्षरी";
            case "MR:date" -> "दिनांक";
            case "EN:dob" -> "Date of birth";
            case "EN:sign" -> "Patient's signature";
            case "EN:guardian" -> "Guardian's signature, name and relationship (if under 18)";
            case "EN:staff" -> "Staff signature";
            case "EN:date" -> "Date";
            default -> "Patient";
        };
    }
}
