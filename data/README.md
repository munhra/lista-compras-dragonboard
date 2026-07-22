# Dados do catálogo

- `input/itens_compra.csv`: preferências fornecidas pelo usuário. O arquivo original é preservado sem alterações.
- `catalog/catalog_review.json`: todos os itens do CSV, ordenados por frequência, normalizados apenas para busca e classificados para revisão.
- `catalog/cosmos_candidates.md`: até cinco candidatos por produto, com links para conferência no Cosmos.
- `catalog/cosmos_candidates.json`: a mesma seleção em formato estruturado para processamento posterior.
- `catalog/catalog_approved.json`: será criado somente depois da confirmação manual de cada correspondência com GTIN.
- `catalog/catalog_internal.json`: códigos Code 128 internos para produtos sem GTIN fixo, usando o prefixo `INT:`.
- `catalog/catalog_prices.json`: preços iniciais consolidados pela mediana nacional retornada pela Cnova, com data e quantidade de lojas.
- `catalog/catalog_images.json`: origem e caminho local das imagens normalizadas para uso offline.

## Regra de segurança dos dados

Resultados de busca do Cosmos são candidatos, não decisões automáticas. Marca, variante e embalagem devem coincidir antes de um GTIN entrar em `catalog_approved.json`. Produtos de peso variável ou hortifruti podem não ter GTIN de fabricante e devem usar um código interno ou PLU.

Preços da Cnova Tech só são consultados depois da aprovação do GTIN. As respostas brutas e chaves de API não são versionadas.

## Preparação e consultas

1. Execute `python tools/prepare_catalog.py` para recriar a revisão de todos os itens do CSV.
2. Copie `.env.example` para `.env` e preencha as credenciais localmente.
3. Execute `python tools/enrich_catalog.py cosmos` para consultar os produtos embalados. Resultados ambíguos permanecem candidatos.
4. Confirme os candidatos e crie `data/catalog/catalog_approved.json` seguindo o exemplo.
5. Execute `python tools/enrich_catalog.py cnova` e depois `python tools/summarize_cnova_prices.py` para obter e consolidar os preços dos GTINs aprovados.
6. Execute `python tools/download_product_images.py` para baixar e normalizar as imagens e `python tools/export_android_catalog.py` para atualizar o asset do APK.

O processo do Cosmos é retomável e usa no máximo 25 consultas por execução por padrão. Respostas existentes são reutilizadas; altere `COSMOS_MAX_QUERIES` somente se o seu plano permitir. O plano gratuito atual da Cnova permite 50 consultas mensais, suficiente para validar os produtos uma vez.
