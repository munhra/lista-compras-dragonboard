# Lista de Compras — DragonBoard 410c

Aplicativo Android offline, em Java/XML, para Android 5.1.1 (API 22). O leitor USB é tratado como teclado HID: o app acumula os caracteres e processa o código quando recebe `Enter`.

Além da interface Android nativa, o aplicativo serve um painel HTTPS autenticado em
`https://munhra-compras.duckdns.org`. A própria DragonBoard emite e renova automaticamente o
certificado Let's Encrypt; não há túnel ou proxy em nuvem.

## Versão mínima

O catálogo SQLite é criado na primeira execução com:

| Código | Produto | Preço de teste |
|---|---|---:|
| `7891000100103` | Arroz 5 kg | R$ 24,90 |
| `7891910000197` | Feijão 1 kg | R$ 8,99 |
| `7894900011517` | Café 500 g | R$ 15,90 |

Ler novamente o mesmo código soma uma unidade. O catálogo e as listas ficam em `shopping.db`, sem acesso à rede. Ao finalizar uma compra, a lista atual é preservada no histórico SQLite e uma nova lista vazia é aberta. Instalações atualizadas da versão 0.2.0 migram automaticamente o carrinho existente para esse formato.

Comandos especiais (também podem ser digitados e finalizados com Enter):

| Código numérico para etiqueta | Código textual | Ação |
|---|---|---|
| `900000000001` | `CMD:CLEAR` | Limpa o carrinho |
| `900000000002` | `CMD:UNDO` | Remove uma unidade do último produto |
| `900000000003` | `CMD:FINISH` | Sinaliza a finalização e mantém os dados locais |
| `900000000004` | `CMD:UP` | Rola a lista uma página para cima |
| `900000000005` | `CMD:DOWN` | Rola a lista uma página para baixo |
| `900000000006` | `CMD:BACKUP` | Cria o backup e o envia aos destinos configurados |

## Compilar o APK

Pré-requisitos: Android Studio com JDK 17, Android SDK Platform 35 e Build Tools instalados. A API de compilação pode ser mais nova; `minSdk 22` é o que garante instalação no Android 5.1.1. O projeto não usa AndroidX, Compose ou bibliotecas de terceiros.

1. Abra esta pasta no Android Studio e aguarde a sincronização do Gradle.
2. Use **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
3. O APK de desenvolvimento será criado em `app/build/outputs/apk/debug/app-debug.apk`.

O repositório inclui o Gradle Wrapper. Na primeira compilação, ele baixa a distribuição compatível com o Android Gradle Plugin 9.0.1 e usa JDK 17. Também é possível executar `gradlew.bat assembleDebug` na raiz em uma estação Windows já configurada.

## Instalar na DragonBoard

1. Na placa, habilite **Opções do desenvolvedor > Depuração USB**. Para instalação manual, habilite também fontes desconhecidas.
2. Conecte a placa ao computador e confirme a autorização RSA exibida no Android.
3. Confira a conexão com `adb devices`.
4. Instale ou atualize com:

   ```text
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

5. Abra **Lista de Compras**, conecte o scanner USB à porta host/OTG e configure o scanner para enviar sufixo Enter (CR) depois de cada leitura.

Para abrir pelo ADB:

```text
adb shell am start -n br.com.dragonboard.listacompras/.MainActivity
```

## Painel web HTTPS

O endereço aparece no rodapé da tela Android como `https://munhra-compras.duckdns.org:10443`. A própria
DragonBoard atualiza o IPv4 no DuckDNS e o roteador encaminha TCP `10443` para
`192.168.15.6:8443`. A porta HTTP interna `8080` só fornece diagnóstico e redireciona para HTTPS;
o painel e sua autenticação não são servidos em HTTP. As portas externas 80 e 443 não são
necessárias; a porta alta evita o bloqueio de entrada observado na conexão Vivo.

Rotas disponíveis nesta fase:

| Rota | Conteúdo |
|---|---|
| `/login` | Autenticação persistente do único usuário do painel |
| `/painel` | Lista de compras e importação NFC-e, após o login |
| `/api/v1/public/summary` | Resumo público dos últimos 12 meses, com totais e categorias |
| `/` | Apresentação pública com gráficos e dados reais consolidados |
| `/compras` | Histórico e administração das compras importadas |
| `/compras/{id}` | Detalhes e itens de uma compra |
| `/relatorios` | Totais mensais, gastos por estabelecimento e evolução de preços |
| `/produtos-comprados` | Produtos das notas disponíveis para associação |
| `/pendencias` | Atalho compatível para produtos comprados |
| `/produtos` | Itens impressos e suas alternativas concretas |
| `/produtos-reais` | Catálogo pesquisável de produtos concretos |
| `/produtos/{id}` | Detalhes, códigos e ocorrências do produto |
| `/itens-planejados` | Atalho compatível para os itens impressos |
| `/configuracoes` | Backup, restauração e estado do armazenamento |
| `/api/v1/dashboard` | Resumo em JSON e itens recentes |
| `/api/v1/products` | Consulta paginada e cadastro do catálogo |
| `/api/v1/shopping-items` | Gestão dos itens planejados e associações |
| `/api/v1/reports/summary` | Indicadores de compras por período |
| `/api/v1/reports/products/{id}/prices` | Evolução do preço de um produto |
| `/api/v1/auth/login` | Cria a sessão persistente do navegador |
| `/api/v1/auth/logout` | Encerra a sessão neste navegador |
| `/health` | Estado básico do servidor |

HTML, CSS e JavaScript são empacotados no APK. O painel não usa CDN, fontes remotas, telemetria ou APIs externas. Se o Wi-Fi ainda não tiver recebido um endereço, o aplicativo mostrará que está aguardando a rede.

### Autenticação do painel

A página inicial `/` apresenta o aplicativo com dados reais consolidados: gastos mensais,
quantidade de compras, ticket médio e participação das categorias. O resumo público cobre
os últimos 12 meses, incluindo o atual, e exclui compras arquivadas. O botão **Entrar** leva
ao login e, após autenticar, ao painel em `/painel`.

Somente a apresentação, seus estilos/scripts, a API `/api/v1/public/summary`, o login e a
verificação mínima em `/health` ficam disponíveis sem autenticação. Os detalhes das notas,
produtos, estabelecimentos e todas as operações de alteração continuam protegidos.
Existe inicialmente um único usuário configurado localmente pelo `.env`. Usuário e senha não
entram no código nem no Git. Durante a importação, a senha é transformada com PBKDF2 e salt
aleatório; o material resultante é cifrado pelo Android Keystore. O navegador recebe um cookie
de sessão assinado, `Secure`, `HttpOnly` e
`SameSite=Strict`,
válido por até 365 dias. A chave que assina a sessão é gerada na primeira execução e fica
somente no armazenamento privado da instalação. Limpar os dados do navegador, reinstalar o
aplicativo ou usar **Sair** exige uma nova autenticação.

Cinco credenciais incorretas no mesmo intervalo bloqueiam temporariamente novas tentativas
daquele endereço. O servidor HTTPS também envia HSTS, CSP, `nosniff`, proteção contra frames e
política de referência restrita.

### Certificado e renovação

Copie `.env.example` para `.env`, preencha `DUCKDNS_SUBDOMAIN`, `DUCKDNS_TOKEN`, `WEB_USERNAME`,
`WEB_PASSWORD`, `BACKUP_API_URL` e `BACKUP_API_TOKEN` localmente e
importe o arquivo uma única vez por ADB. O `.env` é ignorado pelo Git, nunca entra no APK e não
deve ser compartilhado. Na importação, o token e as credenciais derivadas são cifrados com
chaves RSA não exportáveis do Android Keystore e o arquivo temporário da DragonBoard é removido.

O backup diário cria uma cópia SQLite consistente, valida o banco localmente e envia o arquivo
por HTTPS ao Worker `dragonboard-backup-api`. O Worker confirma o SHA-256, grava no bucket privado
R2 e mantém somente as 14 cópias mais recentes. Uma pasta escolhida pelo seletor do Android pode
ser usada como segundo destino, mas não é obrigatória para o envio em nuvem.

Na primeira inicialização configurada, o serviço cria dois pares RSA independentes no
armazenamento privado e excluído do backup: uma chave de conta ACME e uma chave exclusiva do
domínio. O desafio DNS-01 é publicado pela API TXT do DuckDNS e confirmado em resolvedores DNS
públicos antes da validação. Após a emissão, o TXT temporário é removido e o certificado é
instalado no servidor TLS da porta `8443`. A validade é verificada a cada 30
minutos e a renovação começa quando restam 15 dias. O certificado raiz ISRG Root X1 oficial é
empacotado somente para permitir que o Android 5.1 valide as conexões HTTPS modernas usadas
pela API ACME e pelo DuckDNS.

A arquitetura, o schema SQLite e os limites da primeira fase estão detalhados em [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

### Wi-Fi ao inicializar

Depois que o aplicativo for aberto pelo menos uma vez, ele recebe a inicialização do Android e, 20 segundos após a conclusão do boot, solicita que o Wi-Fi seja ligado e abre automaticamente a tela principal em portrait. O pequeno atraso permite que o driver Wi-Fi da DragonBoard termine sua inicialização. A conexão é feita pelo próprio Android usando uma rede já cadastrada; nenhuma senha de Wi-Fi é armazenada no aplicativo.

A barra de status do Android permanece visível durante o uso do aplicativo, permitindo consultar horário, conexão e demais indicadores do sistema.

Para validar na DragonBoard, conecte a placa à rede, reinicie normalmente e aguarde a conclusão do boot. O estado pode ser conferido pelo ADB com `adb shell dumpsys wifi`. Algumas imagens Android personalizadas podem impedir aplicativos comuns de alterar o Wi-Fi; nesse caso, procure no log por `WifiBootReceiver` usando `adb logcat`.

### Configuração do Android da DragonBoard

Este display usa landscape como orientação natural. Para manter todo o Android em portrait na posição física testada, desative a rotação automática e selecione a rotação `3`:

```text
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 3
```

Para sincronizar data e hora pela internet e manter o fuso de São Paulo:

```text
adb shell settings put global auto_time 1
adb shell settings put global auto_time_zone 0
adb shell setprop persist.sys.timezone America/Sao_Paulo
adb shell settings put global ntp_server time.google.com
```

O descanso de tela pode permanecer configurado em cinco minutos para preservar o LCD. O leitor USB HID acorda o dispositivo ao enviar uma leitura.

Se o scanner usa layout de teclado diferente, teste primeiro os três EANs numéricos. O tempo entre caracteres aceito é de até 1,5 s; uma pausa maior reinicia o buffer.

## Backup e restauração

O painel `/configuracoes` permite solicitar a seleção de uma pasta, criar um backup imediato
e iniciar uma restauração. A concessão da pasta e a confirmação final da restauração acontecem
na tela Android da DragonBoard.

O aplicativo usa o Storage Access Framework do Android: guarda somente a URI autorizada da
pasta, sem senha, token OAuth ou chave privada. Depois da primeira seleção, um `JobScheduler`
executa o backup a cada 24 horas quando há rede sem medição e mantém as 14 cópias mais recentes.
Cada arquivo recebe o nome `lista-compras-AAAA-MM-DD_HH-mm-ss.sqlite`.

Antes de gravar, o banco é copiado sob transação exclusiva e a cópia passa por
`PRAGMA integrity_check`, verificação da versão e das tabelas essenciais. A restauração aceita
backups SQLite a partir da versão 10 e aplica a migração necessária, cria uma cópia local de emergência, interrompe
temporariamente o painel e reverte para o banco anterior se a abertura falhar.

O destino pode ser armazenamento local, USB ou um provedor de nuvem que apareça no seletor de
documentos. A imagem Android 5.1.1 atualmente instalada na DragonBoard possui o seletor padrão,
mas não possui um provedor do Google Drive. Não é recomendado instalar uma versão antiga e sem
suporte do Drive apenas para habilitar essa opção.

## Administração das compras

O histórico separa compras ativas e arquivadas. Arquivar preserva integralmente o cabeçalho e os
itens da NFC-e, mantém a chave de acesso protegida contra nova importação e permite restauração
posterior. Enquanto arquivada, a compra não participa dos produtos aguardando associação, das
ocorrências dos produtos nem do cálculo da média histórica.

## Imagens dos produtos

A tela de detalhes de um produto real aceita envio manual de JPG, PNG ou WebP de até 12 MB.
A DragonBoard corrige a orientação disponível no EXIF, reduz e centraliza a imagem em uma cópia
JPEG de 800 × 800. A cópia normalizada é mantida no SQLite e materializada no diretório privado
do aplicativo, permitindo que catálogo, itens impressos e carrinho usem a mesma imagem e que o
backup do banco a preserve. A imagem pode ser substituída ou removida sem alterar GTINs,
associações ou histórico. Nenhuma busca automática por GTIN ou integração com Cosmos é feita.

## Códigos de barras para teste

A folha A4 do catálogo completo está em [`output/pdf/codigos_barras_catalogo_completo.pdf`](output/pdf/codigos_barras_catalogo_completo.pdf). Ela reúne 38 códigos internos `SHOP:nnn` e 6 comandos. Cada código representa uma intenção da lista e pode aceitar vários produtos concretos. Imprima em tamanho real (100%), sem ajustar à página.

O comando de backup também está disponível isoladamente em [`output/barcodes/comando_backup_900000000006.png`](output/barcodes/comando_backup_900000000006.png). O leitor deve estar configurado para enviar `Enter`/`CR` após a leitura.

A folha reduzida de testes continua disponível em [`output/pdf/codigos_barras_teste.pdf`](output/pdf/codigos_barras_teste.pdf).

Para recriar os arquivos após alterar produtos ou comandos, execute `tools/export_android_catalog.py`, `tools/generate_catalog_barcodes.py` e `tools/generate_test_barcodes.py` com Python e ReportLab instalados.

## Catálogo de preferências

O CSV fornecido e o fluxo seguro de enriquecimento por Cosmos/Cnova estão documentados em [`data/README.md`](data/README.md). GTINs e preços só entram no SQLite depois da confirmação dos candidatos; tokens e respostas brutas das APIs não são versionados.

## Evolução prevista

Integrações com Bluesoft Cosmos e Cnova Tech devem ser acrescentadas atrás de uma interface de sincronização, mantendo SQLite como fonte local. Credenciais e chamadas HTTP não fazem parte desta versão; isso preserva o funcionamento totalmente offline e evita acoplar o núcleo a serviços futuros.
