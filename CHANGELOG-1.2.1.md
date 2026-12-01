# Acesso60 1.2.1 (versionCode 3)

Fusão da branch `main` (núcleo 1.2.0) com a linha do app 1.1.x (ligar, abrir qualquer app, debounce, alias).

## Núcleo (`:core`) — base: `main`
- `Command.SendMessage`, `VoiceMessageCoordinator`, `MessagingAppCatalog`, `ScreenReading`,
  `ScreenPrivacyPolicy`, `SafeExecutionLogger` (da `main`).
- **Acrescentado:** `Command.Call` ("ligar para <contato>") com validação e política de risco
  (ligar exige confirmação) e interpretação de "ligar/liga/ligue/chamar para ...".
- Testes novos: UT-06, UT-06b (interpretador) e UT-05d (risco).

## App (`:app`) — base: linha 1.1.x
- Abrir qualquer app instalado (`InstalledAppsSource`, `AppNameMatcher`), `CallCommandHandler` +
  `ContactPhoneMatcher`, debounce, logging, alias, provider JSON, ícones (mipmap), manifest com
  `<queries>`, `READ_CONTACTS` e `CALL_PHONE`.
- Versão: versionCode 3, versionName 1.2.1.

## Integração Android de mensagens incorporada nesta fonte
- `SendMessageCommandHandler`, resolução/matching de contatos e intents para WhatsApp, WhatsApp Business e SMS.
- `AutoSendRequests` e `SendButtonMatcher` no serviço de acessibilidade, com automação armada somente para app e pedido selecionados.
- `VoiceMessageCoordinator` e fala de prompts ligados ao `RealAssistantController` e ao `MainActivity`.
- Botão de acessibilidade do Android registrado pelo `Acesso60AccessibilityService`; ao tocá-lo, a atividade recebe um intent e inicia a escuta pelo `AssistantViewModel`.
- Ligação exige confirmação; com `CALL_PHONE` autorizado inicia a chamada, e sem essa autorização abre o discador com instrução para concluir manualmente.
- Testes unitários de contatos, URI, handler e estado do envio automático.

Esses adaptadores foram incorporados a partir de `acesso60-RT04-atualizado.zip`, mantendo como base os recursos de app e núcleo da fonte 1.2.1. O build e a validação em dispositivo ainda precisam ser executados no ambiente Android do usuário.
