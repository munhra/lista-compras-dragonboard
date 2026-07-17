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

## Compilar o APK

Pré-requisitos: Android Studio com JDK 11, Android SDK Platform 35 e Build Tools instalados. A API de compilação pode ser mais nova; `minSdk 22` é o que garante instalação no Android 5.1.1. O projeto não usa AndroidX, Compose ou bibliotecas de terceiros.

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

Se o scanner usa layout de teclado diferente, teste primeiro os três EANs numéricos. O tempo entre caracteres aceito é de até 1,5 s; uma pausa maior reinicia o buffer.

## Códigos de barras para teste

A folha A4 pronta para impressão está versionada em [`output/pdf/codigos_barras_teste.pdf`](output/pdf/codigos_barras_teste.pdf). Imprima em tamanho real (100%), sem ajustar à página. Há também uma prévia PNG na mesma pasta.

Para recriar os arquivos após alterar produtos ou comandos, execute `tools/generate_test_barcodes.py` com Python e ReportLab instalados.

## Evolução prevista

Integrações com Bluesoft Cosmos e Cnova Tech devem ser acrescentadas atrás de uma interface de sincronização, mantendo SQLite como fonte local. Credenciais e chamadas HTTP não fazem parte desta versão; isso preserva o funcionamento totalmente offline e evita acoplar o núcleo a serviços futuros.
