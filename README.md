# Lista de Compras — DragonBoard 410c

Aplicativo Android offline, em Java/XML, para Android 5.1.1 (API 22). O leitor USB é tratado como teclado HID: o app acumula os caracteres e processa o código quando recebe `Enter`.

## Versão mínima

O catálogo SQLite é criado na primeira execução com:

| Código | Produto | Preço de teste |
|---|---|---:|
| `7891000100103` | Arroz 5 kg | R$ 24,90 |
| `7891910000197` | Feijão 1 kg | R$ 8,99 |
| `7894900011517` | Café 500 g | R$ 15,90 |

Ler novamente o mesmo código soma uma unidade. O catálogo e o carrinho ficam em `shopping.db`, sem acesso à rede.

Comandos especiais (também podem ser digitados e finalizados com Enter):

| Código numérico para etiqueta | Código textual | Ação |
|---|---|---|
| `900000000001` | `CMD:CLEAR` | Limpa o carrinho |
| `900000000002` | `CMD:UNDO` | Remove uma unidade do último produto |
| `900000000003` | `CMD:FINISH` | Sinaliza a finalização e mantém os dados locais |
| `900000000004` | `CMD:UP` | Rola a lista uma página para cima |
| `900000000005` | `CMD:DOWN` | Rola a lista uma página para baixo |

## Compilar o APK

Pré-requisitos: Android Studio com JDK 17, Android SDK Platform 35 e Build Tools instalados. A API de compilação pode ser mais nova; `minSdk 22` é o que garante instalação no Android 5.1.1. O projeto não usa AndroidX, Compose ou bibliotecas de terceiros.

1. Abra esta pasta no Android Studio e aguarde a sincronização do Gradle.
2. Use **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
3. O APK de desenvolvimento será criado em `app/build/outputs/apk/debug/app-debug.apk`.

O repositório não inclui o Gradle Wrapper binário. Na primeira abertura, o Android Studio baixa uma distribuição compatível com o Android Gradle Plugin 9.0.1 (Gradle 9.1 ou superior) e usa JDK 17. Para uma estação de build já configurada, também é possível executar `gradle assembleDebug` na raiz.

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

## Códigos de barras para teste

A folha A4 do catálogo completo está em [`output/pdf/codigos_barras_catalogo_completo.pdf`](output/pdf/codigos_barras_catalogo_completo.pdf). Ela reúne os 34 GTINs confirmados, 4 códigos internos e 5 comandos em uma única página. Imprima em tamanho real (100%), sem ajustar à página.

A folha reduzida de testes continua disponível em [`output/pdf/codigos_barras_teste.pdf`](output/pdf/codigos_barras_teste.pdf).

Para recriar os arquivos após alterar produtos ou comandos, execute `tools/export_android_catalog.py`, `tools/generate_catalog_barcodes.py` e `tools/generate_test_barcodes.py` com Python e ReportLab instalados.

## Catálogo de preferências

O CSV fornecido e o fluxo seguro de enriquecimento por Cosmos/Cnova estão documentados em [`data/README.md`](data/README.md). GTINs e preços só entram no SQLite depois da confirmação dos candidatos; tokens e respostas brutas das APIs não são versionados.

## Evolução prevista

Integrações com Bluesoft Cosmos e Cnova Tech devem ser acrescentadas atrás de uma interface de sincronização, mantendo SQLite como fonte local. Credenciais e chamadas HTTP não fazem parte desta versão; isso preserva o funcionamento totalmente offline e evita acoplar o núcleo a serviços futuros.
