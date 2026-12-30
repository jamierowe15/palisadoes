// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.core;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

/** The three ISO 20022 messages the platform speaks: pacs.008 in, pacs.002 out, camt.053 for reconciliation. */
public final class Iso20022 {

    public record CreditTransfer(String messageId, String endToEndId, Money amount,
                                 String debtorName, String debtorAccount,
                                 String creditorName, String creditorAccount) {}

    public record StatementLine(String endToEndId, Money amount) {}

    /** The message can never succeed, however often it is retried. */
    public static final class InvalidMessage extends RuntimeException {
        public InvalidMessage(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private Iso20022() {}

    public static CreditTransfer parsePacs008(String xml) {
        try {
            Element root = parse(xml).getDocumentElement();
            Element tx = child(root, "CdtTrfTxInf");
            Element amount = child(tx, "IntrBkSttlmAmt");
            return new CreditTransfer(
                    text(root, "MsgId"),
                    text(tx, "EndToEndId"),
                    Money.parse(amount.getTextContent().trim(), amount.getAttribute("Ccy")),
                    text(child(tx, "Dbtr"), "Nm"), text(child(tx, "DbtrAcct"), "Id"),
                    text(child(tx, "Cdtr"), "Nm"), text(child(tx, "CdtrAcct"), "Id"));
        } catch (InvalidMessage e) {
            throw e;
        } catch (Exception e) {
            throw new InvalidMessage("Not a usable pacs.008: " + e.getMessage(), e);
        }
    }

    /** Status report. ACSC means settled, RJCT means rejected. */
    public static String pacs002(String originalMessageId, String endToEndId, boolean settled, String reason) {
        return """
                <Document xmlns="urn:iso:std:iso:20022:tech:xsd:pacs.002.001.10"><FIToFIPmtStsRpt>\
                <GrpHdr><MsgId>%s-STS</MsgId></GrpHdr><TxInfAndSts><OrgnlGrpInf><OrgnlMsgId>%s</OrgnlMsgId></OrgnlGrpInf>\
                <OrgnlEndToEndId>%s</OrgnlEndToEndId><TxSts>%s</TxSts><StsRsnInf><AddtlInf>%s</AddtlInf></StsRsnInf>\
                </TxInfAndSts></FIToFIPmtStsRpt></Document>""".formatted(escape(originalMessageId),
                escape(originalMessageId), escape(endToEndId), settled ? "ACSC" : "RJCT", escape(reason));
    }

    public static List<StatementLine> parseCamt053(String xml) {
        try {
            var entries = parse(xml).getElementsByTagNameNS("*", "Ntry");
            List<StatementLine> lines = new ArrayList<>();
            for (int i = 0; i < entries.getLength(); i++) {
                Element entry = (Element) entries.item(i);
                Element amount = child(entry, "Amt");
                Money money = Money.parse(amount.getTextContent().trim(), amount.getAttribute("Ccy"));
                lines.add(new StatementLine(text(entry, "EndToEndId"),
                        "DBIT".equals(text(entry, "CdtDbtInd")) ? money.negate() : money));
            }
            return lines;
        } catch (InvalidMessage e) {
            throw e;
        } catch (Exception e) {
            throw new InvalidMessage("Not a usable camt.053: " + e.getMessage(), e);
        }
    }

    private static Document parse(String xml) throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        // A payment file must not be able to read server files or expand into gigabytes.
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        var builder = factory.newDocumentBuilder();
        builder.setErrorHandler(null);
        return builder.parse(new InputSource(new StringReader(xml)));
    }

    private static Element child(Element parent, String name) {
        var found = parent.getElementsByTagNameNS("*", name);
        if (found.getLength() == 0) {
            throw new InvalidMessage("Missing " + name, null);
        }
        return (Element) found.item(0);
    }

    private static String text(Element parent, String name) {
        String value = child(parent, name).getTextContent().trim();
        if (value.isEmpty()) {
            throw new InvalidMessage("Empty " + name, null);
        }
        return value;
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
