package br.com.dragonboard.listacompras.service;

import br.com.dragonboard.listacompras.Product;
import br.com.dragonboard.listacompras.PurchaseItem;
import br.com.dragonboard.listacompras.nfce.NfceImportResult;
import br.com.dragonboard.listacompras.nfce.NfceReceipt;
import br.com.dragonboard.listacompras.nfce.NfceSpClient;
import br.com.dragonboard.listacompras.nfce.NfceSpQrCode;
import br.com.dragonboard.listacompras.repository.ProductRepository;
import br.com.dragonboard.listacompras.repository.PurchaseRepository;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class NfceImportService {
    private final NfceSpClient client;
    private final ProductRepository products;
    private final PurchaseRepository purchases;

    public NfceImportService(NfceSpClient client, ProductRepository products,
                             PurchaseRepository purchases) {
        this.client = client;
        this.products = products;
        this.purchases = purchases;
    }

    public NfceImportResult importFromQrCode(String qrContent) throws IOException {
        NfceSpQrCode qrCode = NfceSpQrCode.parse(qrContent);
        if (purchases.existsByAccessKey(qrCode.accessKey)) {
            return new NfceImportResult(-1, true, qrCode.accessKey, null,
                    0, 0, 0, 0);
        }

        NfceReceipt receipt = client.fetch(qrCode);
        List<PurchaseItem> purchaseItems = new ArrayList<PurchaseItem>();
        int linkedItems = 0;
        for (NfceReceipt.Item item : receipt.items) {
            Product gtinProduct = item.reportedGtin == null ? null :
                    products.findByGtin(item.reportedGtin);
            Product merchantProduct = products.findByMerchantCode(receipt.merchantCnpj,
                    item.merchantCode);
            Product product = gtinProduct != null && merchantProduct != null &&
                    gtinProduct.id != merchantProduct.id ? null :
                    (gtinProduct != null ? gtinProduct : merchantProduct);
            Long productId = product == null ? null : product.id;
            if (productId != null) linkedItems++;
            purchaseItems.add(new PurchaseItem(productId, item.merchantCode, item.reportedGtin,
                    item.description, item.quantity, item.unit, item.unitPriceCents,
                    0, item.totalCents));
        }
        long purchaseId = purchases.createPurchaseWithItems(receipt.accessKey,
                receipt.merchantCnpj, receipt.merchantName, receipt.issuedAt,
                receipt.totalCents, receipt.discountCents, purchaseItems);
        if (purchaseId == -1) {
            return new NfceImportResult(-1, true, receipt.accessKey,
                    receipt.merchantName, receipt.items.size(), linkedItems,
                    receipt.totalCents, receipt.discountCents);
        }
        return new NfceImportResult(purchaseId, false, receipt.accessKey,
                receipt.merchantName, receipt.items.size(), linkedItems,
                receipt.totalCents, receipt.discountCents);
    }
}
