# Arquitetura local Android + HTTP

## Objetivos e limites

A DragonBoard continua executando um único aplicativo Android nativo, compatível com Android 5.1.1/API 22. A interface principal permanece em Java/XML e recebe o leitor USB como teclado HID na `MainActivity`. Não há WebView, AndroidX ou Compose.

O painel HTTP é uma visualização adicional dos mesmos dados locais e permite importar
NFC-e emitidas no estado de São Paulo. Nenhuma porta precisa ser exposta no roteador.

## Componentes

```text
Leitor HID -> MainActivity -> ShoppingListService ----+
                                                     +-> ShoppingListRepository -> shopping.db
Navegador -> LocalHttpServer -> DashboardService ----+
                            +-> ReportingService -----+
                            +-> NfceImportService ----+
Android/JobScheduler -> DatabaseBackupManager -> DocumentsProvider
```

- `ShoppingApplication` mantém um `AppContainer` por processo.
- `ShoppingDb` é responsável somente pelo ciclo de vida e pelas migrações do SQLite.
- `ProductRepository`, `ShoppingItemRepository` e `ShoppingListRepository` concentram SQL e transações.
- `ShoppingListService` oferece as operações usadas pela Activity: adicionar, limpar, desfazer, finalizar e consultar.
- `DashboardService` monta a leitura usada pelo servidor.
- `ReportingService` calcula indicadores a partir das NFC-e não arquivadas, sem tabelas
  de agregação. Totais mensais usam o cabeçalho da compra e recorrem à soma dos itens
  somente quando o total da NFC-e não está disponível.
- `LocalHttpServerService` mantém o NanoHTTPD ativo independentemente da recriação da Activity.
- `LocalHttpServer` aceita apenas rotas e métodos explicitamente definidos.
- `WebAuthenticationService` verifica a credencial importada do `.env` com PBKDF2, limita
  tentativas e emite sessões HMAC persistentes usando uma chave privada por instalação.
- `HttpsSettings` cifra separadamente o token DuckDNS e o material derivado da credencial web
  usando chaves RSA não exportáveis do Android Keystore; nenhum segredo é empacotado no APK.
- `NfceImportService` valida o QR Code, consulta o DANFE público da SEFAZ-SP e grava
  cabeçalho e itens em uma única transação.
- `NetworkAddressResolver` descobre o IPv4 da interface Wi-Fi ou Ethernet para exibição na tela.
- `DatabaseBackupManager` cria, valida e restaura cópias SQLite.
- `BackupJobService` envia uma cópia diária à pasta previamente autorizada pelo Android.

O helper SQLite é compartilhado dentro do processo. Alterações são transacionais e as requisições HTTP usam as threads do NanoHTTPD, sem acessar views ou estado da Activity.

## Servidores HTTP e HTTPS

- Implementação: `org.nanohttpd:nanohttpd:2.3.1`, módulo core.
- Porta HTTP interna `8080`: somente `/health` e redirecionamento absoluto para HTTPS; não
  precisa ser publicada no roteador.
- Porta HTTPS interna `8443`: painel, autenticação e APIs. O roteador publica a porta externa
  TCP `10443`, escolhida porque a entrada TCP `443` é bloqueada na conexão Vivo testada.
- Hostname: configurado por `.env` e mantido pela API do DuckDNS; a instalação inicial usa
  `munhra-compras.duckdns.org`.
- Runtime: todos os recursos visuais estão dentro do APK. A única conexão de saída do
  importador é HTTPS para `nfce.fazenda.sp.gov.br`; o gerenciador TLS acessa a API ACME da
  Let's Encrypt somente para emissão e renovação.
- Ciclo de vida: Android `Service` não exportado e `START_STICKY`.
- API de leitura: `GET`/`HEAD` em `/`, `/assets/app.css`, `/assets/app.js`, `/health`
  e `/api/v1/dashboard`.
- API NFC-e: `POST /api/v1/nfce/decode-qr` e `POST /api/v1/nfce/import`.
- Relatórios: `GET /relatorios`, `GET /api/v1/reports/summary` e
  `GET /api/v1/reports/products/{id}/prices`.
- Segurança: rotas fechadas por padrão, autenticação obrigatória, cookie persistente
  `Secure`/`HttpOnly`/`SameSite=Strict`, HSTS, limitação de tentativas, CSP, `nosniff`, limite de upload,
  allowlist HTTPS da SEFAZ-SP e cabeçalho customizado nas mutações para bloquear formulários
  cross-site.

As chaves RSA da conta ACME e do domínio são distintas, geradas na DragonBoard e armazenadas em
`noBackupFilesDir/https`. O cliente implementa ACME v2 conforme RFC 8555, publica o desafio
DNS-01 pela API TXT do DuckDNS, confirma a propagação por consulta DNS, instala a cadeia PEM e
tenta renovar quando faltam 15 dias. O token entra uma única vez por arquivo privado, é cifrado
com chave não exportável do Android Keystore e não é incluído no APK. A raiz pública ISRG Root
X1 permite que o Android 5.1 valide as conexões modernas usadas na emissão e no DDNS.

## Backup

A pasta de destino é escolhida com `ACTION_OPEN_DOCUMENT_TREE` e a permissão de leitura/escrita
é persistida. Essa escolha limita o acesso do aplicativo à árvore selecionada e evita credenciais
de serviços de nuvem no APK. A tela web pode solicitar que o seletor seja aberto, mas não pode
conceder a permissão em nome do Android.

Os backups usam uma transação exclusiva no modo de journal padrão, são validados antes do envio
e têm retenção de 14 arquivos. O trabalho diário exige rede não medida. A restauração é sempre
manual, aceita schemas a partir da versão 10, cria uma cópia de emergência e interrompe o
servidor HTTP durante a substituição atômica do arquivo.

## SQLite versão 16

Produtos usam identidade interna e seus códigos ficam em `product_gtins`,
`product_local_codes` e `merchant_product_codes`. Compras realizadas são armazenadas em
`purchases` e `purchase_items`; itens não associados permanecem com `product_id` nulo.

`purchases.archived_at` implementa a remoção reversível de uma importação. Compras arquivadas
continuam reservando sua chave de acesso, mas não participam das associações pendentes, das
ocorrências dos produtos nem do cálculo da média histórica.

`product_images` guarda a cópia JPEG normalizada enviada manualmente pelo painel. O arquivo em
`files/product_images` é uma materialização para a interface Android e pode ser refeito a partir
do BLOB após uma restauração. Imagens originais não são guardadas, evitando crescimento
desnecessário, e não existe consulta automática a catálogos externos.

Um produto concreto pode ter zero ou mais GTINs. `product_gtins.is_primary` marca o código
preferido para exibição e para futuras fontes de imagem, com índice parcial garantindo no
máximo um GTIN principal por produto. Adicionar, remover ou trocar o principal é uma operação
local: nesta fase não há consulta ao Cosmos nem a qualquer catálogo externo.

Itens planejados e impressos são identidades separadas em `shopping_items`. Cada um recebe
um código interno estável `SHOP:nnn` e pode aceitar vários produtos concretos por meio de
`shopping_item_products`. Um produto concreto pertence a no máximo um item planejado, evitando
ambiguidade quando um GTIN antigo é lido pelo scanner. `shopping_list_items` referencia o item
planejado e preserva seus snapshots; já `purchase_items` continua referenciando o produto
concreto efetivamente encontrado na nota.

A migração 8 → 9 cria inicialmente um item planejado para cada entrada do catálogo embarcado,
associa seu produto concreto original e converte listas abertas ou fechadas sem apagar itens.
Os GTINs e códigos locais antigos continuam aceitos pelo scanner, mas as novas folhas usam os
códigos internos `SHOP:001` a `SHOP:050`.

A migração 9 → 10 acrescenta `is_primary` sem recriar a tabela e preserva todas as associações.
Quando um produto já tem GTINs, o menor código em ordem textual é escolhido como principal
inicial. Um GTIN válido informado por uma NFC-e pode ser associado ao produto confirmado e
torna-se principal somente quando esse produto ainda não possui um principal; ele nunca
substitui silenciosamente uma escolha existente.

A migração 10 → 11 acrescenta o arquivamento reversível das compras e seu índice. A
migração 11 → 12 cria o armazenamento das imagens normalizadas no banco, sem alterar os
arquivos de origem.

A migração 12 → 13 adiciona `shopping_items.printable`, mantendo os itens existentes
imprimíveis, e sincroniza a categoria textual dos produtos concretos com o item planejado ao
qual pertencem. A migração 13 → 14 cria `product_creation_origins`, usada para distinguir
produtos cadastrados manualmente daqueles criados durante uma associação de item comprado.

A migração 14 → 15 normaliza as unidades de produtos e itens planejados (`UN0001` para `UN`
e `KG0001` para `KG`). A migração 15 → 16 acrescenta
`shopping_items.manual_price_cents`, permitindo um preço manual não negativo quando ainda não
há histórico de compras associado. Todas essas migrações preservam os dados e validam a
integridade das chaves estrangeiras.

O comando `CMD:FINISH` continua fechando somente uma lista planejada. Apenas o importador
NFC-e cria uma compra realizada.

### Importação NFC-e paulista

1. O navegador captura uma foto usando o seletor nativo de câmera.
2. A imagem é enviada à DragonBoard e decodificada localmente com ZXing.
3. O conteúdo deve apontar por HTTPS para o domínio e a rota oficiais da SEFAZ-SP.
4. A chave é validada por UF, modelo 65 e dígito verificador.
5. A DragonBoard consulta o DANFE público, valida chave e CNPJ e extrai os snapshots.
6. O repositório impede duplicação pela chave e grava a compra atomicamente.

A consulta usa Conscrypt empacotado no APK para oferecer TLS moderno no Android 5.1,
restrito ao cliente NFC-e e mantendo a validação de certificados e nome do servidor.
Falhas transitórias de conexão recebem uma única nova tentativa por endereço; falhas
de validação TLS não são repetidas. Redirecionamentos continuam limitados a HTTPS
nos domínios oficiais. Erros de transporte apresentam orientação em português,
preservando a exceção original como causa para diagnóstico.

O DANFE resumido paulista normalmente exibe apenas o código do estabelecimento (`cProd`).
O importador nunca presume que esse código seja GTIN. Quando a própria resposta identifica
explicitamente um GTIN válido, ele é preservado em `reported_gtin` e também pode resolver um
produto já conhecido. Ao confirmar a associação de um item comprado, esse GTIN passa a integrar
o produto e vira principal somente se ainda não houver outro; sem identificação explícita,
o item é resolvido apenas por associações previamente confirmadas por CNPJ.

## Próximas evoluções

Os mesmos repositórios poderão suportar exportação CSV/JSON e previsão simples.
Os relatórios atuais calculam totais e intervalos diretamente a partir de `purchases`
e `purchase_items`, excluindo compras arquivadas e preservando os snapshots de preço.

O resumo de relatórios também retorna `categorySpending`, com mês, ID/nome da categoria
e custo em centavos. Cada compra distribui o valor efetivamente pago proporcionalmente
aos totais dos seus itens, conciliando descontos e acréscimos sem descontar duas vezes.
O arredondamento cumulativo em centavos mantém a soma das categorias igual à da compra.
Itens sem produto ou categoria e compras sem custos de itens ficam em “Sem categoria”.
As associações atuais em `shopping_item_products` definem a classificação, incluindo
categorias inativas com histórico. O seletor do card usa os meses do período compartilhado;
meses parcialmente abrangidos pelo filtro mostram apenas os dias incluídos, com aviso.
O gráfico SVG e seus estilos são locais, compatíveis com a CSP e sem dependências externas.
