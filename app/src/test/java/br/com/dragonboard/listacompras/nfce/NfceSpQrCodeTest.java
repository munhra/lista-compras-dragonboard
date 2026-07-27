package br.com.dragonboard.listacompras.nfce;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class NfceSpQrCodeTest {
    private static final String KEY =
            "35230847508411006278651150000750211991750420";

    @Test public void acceptsOfficialProductionUrlVersion2() {
        NfceSpQrCode qr = NfceSpQrCode.parse(
                "https://www.nfce.fazenda.sp.gov.br/NFCeConsultaPublica/Paginas/" +
                        "ConsultaQRCode.aspx?p=" + KEY +
                        "%7C2%7C1%7C1%7C528EB12B1AF1940186B20CAB03A5CE7D25871349");
        assertEquals(KEY, qr.accessKey);
        assertEquals(2, qr.qrVersion);
        assertTrue(NfceSpQrCode.isValidAccessKey(KEY));
    }

    @Test public void acceptsOfficialProductionUrlVersion3() {
        NfceSpQrCode qr = NfceSpQrCode.parse(
                "https://nfce.fazenda.sp.gov.br/qrcode?p=" + KEY + "%7C3%7C1");
        assertEquals(3, qr.qrVersion);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsLookalikeHost() {
        NfceSpQrCode.parse("https://nfce.fazenda.sp.gov.br.example.com/qrcode?p=" +
                KEY + "%7C3%7C1");
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsHomologationReceipt() {
        NfceSpQrCode.parse("https://nfce.fazenda.sp.gov.br/qrcode?p=" +
                KEY + "%7C3%7C2");
    }
}
