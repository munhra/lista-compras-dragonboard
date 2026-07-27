package br.com.dragonboard.listacompras.nfce;

import br.com.dragonboard.listacompras.GtinValidator;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class NfceSpParser {
    private static final Pattern CNPJ_PATTERN =
            Pattern.compile("CNPJ:\\s*([0-9./-]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern CODE_PATTERN =
            Pattern.compile("C[oó]digo:\\s*(.*?)\\s*\\)", Pattern.CASE_INSENSITIVE);
    private static final Pattern GTIN_PATTERN =
            Pattern.compile("(?:GTIN(?:\\s+(?:comercial|tribut[aá]vel))?|EAN|" +
                            "C[oó]digo de barras)\\s*:?\\s*([0-9]{8,14})",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern ISSUE_PATTERN =
            Pattern.compile("Emiss[aã]o:\\s*(\\d{2}/\\d{2}/\\d{4}\\s+\\d{2}:\\d{2}:\\d{2})",
                    Pattern.CASE_INSENSITIVE);

    public NfceReceipt parse(String html, String expectedAccessKey) {
        if (html == null || html.length() == 0) {
            throw new IllegalArgumentException("A SEFAZ-SP retornou uma página vazia");
        }
        Document document = Jsoup.parse(html);
        if (document.selectFirst("#hdfNotaCancelada, #imgInvalido1, #hdfNotaDenegada") != null) {
            throw new IllegalArgumentException("A NFC-e está cancelada ou inválida");
        }

        Element merchantNameElement = document.selectFirst("#u20.txtTopo");
        Element keyElement = document.selectFirst(".chave");
        Element content = document.selectFirst("#conteudo");
        if (merchantNameElement == null || keyElement == null || content == null) {
            throw new IllegalArgumentException("Resposta da SEFAZ-SP não contém um DANFE NFC-e");
        }
        String returnedKey = digitsOnly(keyElement.text());
        if (!expectedAccessKey.equals(returnedKey)) {
            throw new IllegalArgumentException("A chave retornada pela SEFAZ diverge do QR Code");
        }

        Matcher cnpjMatcher = CNPJ_PATTERN.matcher(content.text());
        if (!cnpjMatcher.find()) throw new IllegalArgumentException("CNPJ do emitente não encontrado");
        String cnpj = digitsOnly(cnpjMatcher.group(1));
        if (!cnpj.equals(expectedAccessKey.substring(6, 20))) {
            throw new IllegalArgumentException("CNPJ do DANFE diverge da chave de acesso");
        }

        List<NfceReceipt.Item> items = new ArrayList<NfceReceipt.Item>();
        for (Element row : document.select("#tabResult tr")) {
            Element description = row.selectFirst("td:first-child > .txtTit");
            Element code = row.selectFirst(".RCod");
            Element quantity = row.selectFirst(".Rqtd");
            Element unit = row.selectFirst(".RUN");
            Element unitPrice = row.selectFirst(".RvlUnit");
            Element total = row.selectFirst(".valor");
            if (description == null || code == null || quantity == null || unit == null ||
                    unitPrice == null || total == null) {
                throw new IllegalArgumentException("Item incompleto na resposta da SEFAZ-SP");
            }
            Matcher codeMatcher = CODE_PATTERN.matcher(code.text());
            if (!codeMatcher.find()) {
                throw new IllegalArgumentException("Código de item não encontrado");
            }
            items.add(new NfceReceipt.Item(codeMatcher.group(1).trim(), findReportedGtin(row),
                    description.text().trim(), decimalText(valueAfterColon(quantity.text())),
                    valueAfterColon(unit.text()).trim(), moneyCents(valueAfterColon(unitPrice.text())),
                    moneyCents(total.text())));
        }
        if (items.isEmpty()) throw new IllegalArgumentException("A NFC-e não possui itens consultáveis");

        long totalCents = totalValue(document, "Valor a pagar R$:");
        long discountCents = optionalTotalValue(document, "Descontos R$:");
        long issuedAt = parseIssuedAt(document.select("#infos li").text());
        return new NfceReceipt(returnedKey, cnpj, merchantNameElement.text().trim(), issuedAt,
                totalCents, discountCents, items);
    }

    private long totalValue(Document document, String label) {
        Long value = findTotalValue(document, label);
        if (value == null) throw new IllegalArgumentException(label + " não encontrado");
        return value;
    }

    private long optionalTotalValue(Document document, String label) {
        Long value = findTotalValue(document, label);
        return value == null ? 0 : value;
    }

    private Long findTotalValue(Document document, String expectedLabel) {
        for (Element line : document.select("#totalNota > div")) {
            Element label = line.selectFirst("label");
            Element number = line.selectFirst(".totalNumb");
            if (label != null && number != null &&
                    normalize(label.text()).startsWith(normalize(expectedLabel))) {
                return moneyCents(number.text());
            }
        }
        return null;
    }

    private long parseIssuedAt(String text) {
        Matcher matcher = ISSUE_PATTERN.matcher(text);
        if (!matcher.find()) throw new IllegalArgumentException("Data de emissão não encontrada");
        SimpleDateFormat format = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US);
        format.setLenient(false);
        format.setTimeZone(TimeZone.getTimeZone("America/Sao_Paulo"));
        try {
            Date date = format.parse(matcher.group(1));
            if (date == null) throw new ParseException("Data vazia", 0);
            return date.getTime();
        } catch (ParseException error) {
            throw new IllegalArgumentException("Data de emissão inválida", error);
        }
    }

    private long moneyCents(String value) {
        try {
            BigDecimal amount = new BigDecimal(value.replace("\u00a0", "")
                    .replace(" ", "").replace(".", "").replace(",", "."));
            return amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("Valor monetário inválido: " + value, error);
        }
    }

    private String decimalText(String value) {
        try {
            return new BigDecimal(value.replace(" ", "").replace(".", "")
                    .replace(",", ".")).stripTrailingZeros().toPlainString();
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("Quantidade inválida: " + value, error);
        }
    }

    private String valueAfterColon(String text) {
        int colon = text.indexOf(':');
        return colon < 0 ? text : text.substring(colon + 1);
    }

    private String findReportedGtin(Element row) {
        Element explicit = row.selectFirst("[data-gtin]");
        String candidate = explicit == null ? null : explicit.attr("data-gtin");
        if (candidate == null || candidate.trim().length() == 0) {
            Matcher matcher = GTIN_PATTERN.matcher(row.text());
            if (matcher.find()) candidate = matcher.group(1);
        }
        return GtinValidator.isValid(candidate) ? candidate.trim() : null;
    }

    private String digitsOnly(String value) {
        return value.replaceAll("[^0-9]", "");
    }

    private String normalize(String value) {
        return value.toLowerCase(Locale.US).replaceAll("\\s+", " ").trim();
    }
}
