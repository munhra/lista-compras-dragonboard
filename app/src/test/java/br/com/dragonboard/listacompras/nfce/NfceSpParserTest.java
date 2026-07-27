package br.com.dragonboard.listacompras.nfce;

import org.junit.Test;
import org.junit.Assume;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public final class NfceSpParserTest {
    private static final String KEY =
            "35230847508411006278651150000750211991750420";
    private static final String HTML =
            "<html><body><div id='conteudo'>" +
            "<div class='txtCenter'><div id='u20' class='txtTopo'>" +
            "CIA BRASILEIRA DE DISTRIBUICAO</div><div>CNPJ: 47.508.411/0062-78</div></div>" +
            "<table id='tabResult'>" +
            "<tr><td><span class='txtTit'>BIFE ANCHO MAXX kg</span>" +
            "<span class='RCod'>(Código: 124218 )</span>" +
            "<span class='Rqtd'><strong>Qtde.:</strong>3,032</span>" +
            "<span class='RUN'><strong>UN:</strong>kg</span>" +
            "<span class='RvlUnit'><strong>Vl. Unit.:</strong>29,9</span></td>" +
            "<td><span class='valor'>90,66</span></td></tr>" +
            "<tr><td><span class='txtTit'>REFRI COCA 1.5L</span>" +
            "<span class='RCod'>(Código: 4493457 )</span>" +
            "<span class='RGTIN'>GTIN: 7898215151692</span>" +
            "<span class='Rqtd'><strong>Qtde.:</strong>2</span>" +
            "<span class='RUN'><strong>UN:</strong>UN</span>" +
            "<span class='RvlUnit'><strong>Vl. Unit.:</strong>8,99</span></td>" +
            "<td><span class='valor'>17,98</span></td></tr></table>" +
            "<div id='totalNota'><div><label>Descontos R$:</label>" +
            "<span class='totalNumb'>3,40</span></div>" +
            "<div><label>Valor a pagar R$:</label>" +
            "<span class='totalNumb'>105,24</span></div></div></div>" +
            "<div id='infos'><ul><li><strong>Emissão: </strong>" +
            "06/08/2023 16:46:41 - Via Consumidor</li>" +
            "<li><span class='chave'>3523 0847 5084 1100 6278 6511 5000 0750 " +
            "2119 9175 0420</span></li></ul></div></body></html>";

    @Test public void parsesSpReceiptSnapshots() {
        NfceReceipt receipt = new NfceSpParser().parse(HTML, KEY);
        assertEquals(KEY, receipt.accessKey);
        assertEquals("47508411006278", receipt.merchantCnpj);
        assertEquals("CIA BRASILEIRA DE DISTRIBUICAO", receipt.merchantName);
        assertEquals(10524, receipt.totalCents);
        assertEquals(340, receipt.discountCents);
        assertTrue(receipt.issuedAt > 0);
        assertEquals(2, receipt.items.size());
        assertEquals("124218", receipt.items.get(0).merchantCode);
        assertNull(receipt.items.get(0).reportedGtin);
        assertEquals("3.032", receipt.items.get(0).quantity);
        assertEquals(2990, receipt.items.get(0).unitPriceCents);
        assertEquals(9066, receipt.items.get(0).totalCents);
        assertEquals("7898215151692", receipt.items.get(1).reportedGtin);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsDifferentReturnedAccessKey() {
        new NfceSpParser().parse(HTML, KEY.substring(0, 43) + "1");
    }

    @Test public void parsesCurrentOfficialSpPageWhenLiveTestIsEnabled() throws IOException {
        Assume.assumeTrue(Boolean.getBoolean("nfce.live"));
        String url = "https://www.nfce.fazenda.sp.gov.br/NFCeConsultaPublica/Paginas/" +
                "ConsultaQRCode.aspx?p=" + KEY +
                "%7C2%7C1%7C1%7C528EB12B1AF1940186B20CAB03A5CE7D25871349";
        NfceReceipt receipt = new NfceSpClient(new NfceSpParser())
                .fetch(NfceSpQrCode.parse(url));
        assertEquals(KEY, receipt.accessKey);
        assertEquals("47508411006278", receipt.merchantCnpj);
        assertEquals(11, receipt.items.size());
        assertEquals(25781, receipt.totalCents);
        assertEquals(340, receipt.discountCents);
    }
}
