# Lushisure, application citoyen

Application Android du système d'alerte d'urgence **Alerte Géo**, pensé pour Lubumbashi
(RD Congo), où le réseau mobile coupe souvent.

Un appui long sur le bouton SOS envoie votre position au serveur. Celui-ci trouve le
secouriste disponible le plus proche, et vous le voyez ensuite arriver sur la carte. Vos
proches sont prévenus en même temps.

Le serveur et la présentation complète du projet (problème, mesures, limites) sont dans le
dépôt [alerte-geo-serveur](https://github.com/davidfabkj12/alerte-geo-serveur). L'application des secouristes est
dans [alerte-geo-secouriste](https://github.com/davidfabkj12/alerte-geo-secouriste).

## Fonctionnalités

- **SOS par appui long**, pour éviter les déclenchements accidentels. Si le GPS tarde, la
  dernière position connue est utilisée tout de suite.
- **Type d'incident** : médical, sécurité, incendie, accident, autre.
- **Suivi en temps réel** de l'alerte et de la position du secouriste qui arrive (MQTT).
- **SOS hors ligne** : sans réseau, l'alerte est gardée sur le téléphone et renvoyée dès
  que la connexion revient, même si l'application a été fermée. Le serveur reconnaît un
  renvoi et ne crée jamais l'alerte deux fois.
- **Escalade** : si aucun secouriste ne répond, l'application l'indique et affiche les
  numéros d'urgence de la ville.
- **Repli SMS** (optionnel) : un bouton envoie l'alerte par SMS quand Internet ne passe pas.
- **Réseau de proches** : invitations, recherche, notification quand un proche déclenche
  une alerte.
- Historique de vos alertes, bandeau hors ligne, thème sombre.

## Choix techniques

- Kotlin, View Binding, Fragments et Navigation. Android 7.0 (API 24) minimum.
- Retrofit pour l'API REST. Eclipse Paho `MqttAsyncClient` pour MQTT, choisi parce que
  `MqttAndroidClient` plante sur Android 12 et plus.
- QoS 1 et session persistante pour les notifications : aucun message n'est perdu pendant
  une coupure, ils arrivent à la reconnexion.
- Jeton de session et identité dans `EncryptedSharedPreferences`, exclus des sauvegardes
  Android.
- WorkManager pour le renvoi du SOS hors ligne.

## Lancer l'application

1. Démarrez le serveur (voir le dépôt [alerte-geo-serveur](https://github.com/davidfabkj12/alerte-geo-serveur)).
2. Dans `local.properties` (jamais versionné), indiquez où joindre le serveur :

   ```properties
   # Émulateur : 10.0.2.2 désigne le PC. Téléphone : l'IP WiFi du PC.
   apiHost=10.0.2.2
   apiPort=3000
   mqttPort=1883
   ```

3. Lancez `./gradlew installDebug`, ou ouvrez le projet dans Android Studio.

Pour une version **release**, il faut les adresses de production, sans quoi le build
échoue :

```properties
releaseApiBaseUrl=https://VOTRE_DOMAINE/api/
releaseMqttUrl=wss://VOTRE_DOMAINE/mqtt
# Optionnel : numéro qui reçoit l'alerte par SMS si Internet échoue
smsSecours=+243...
```

Le trafic non chiffré n'est autorisé qu'en debug.

## Disparitions

Dans Profil ou Disparitions, choisissez la ville dont vous voulez suivre les
signalements. Lors de la déclaration, sélectionnez séparément la ville où la
personne a disparu. Le portrait JPEG ou PNG est limité à 5 Mio et 50 mégapixels.
La date et l’heure saisies utilisent le fuseau du téléphone. Une fiche de mineur
est visible avant vérification avec le numéro d’urgence de la ville. Un adulte
attend la validation. En cas de réception incertaine, vérifiez auprès des
validateurs avant de renvoyer le formulaire.

Le serveur doit inclure la [ville du profil](https://github.com/davidfabkj12/alerte-geo-serveur/pull/21).
Pour activer les notifications, enregistrez le package `com.lushi.citoyenne` dans le
même projet Firebase que le serveur, puis placez la configuration Android dans
`app/google-services.json` avant compilation. Ce fichier reste local. Ne placez
jamais la clé privée du compte de service dans l’application.

Sans cette configuration, la consultation et la déclaration restent disponibles
avec un serveur configuré. Utilisez Actualiser pour obtenir les dernières fiches.
Avec Firebase, les abonnements aux sujets de ville sont synchronisés en arrière-plan.
Une notification générique n’est publiée qu’après relecture de la fiche sur le
serveur. L’autorisation de notification et une connexion sont nécessaires.

## Tests

```bash
./verifier.sh
```

Lance les tests unitaires et construit l'APK de debug, comme la CI. Avec
`git config core.hooksPath .githooks`, le script tourne automatiquement avant chaque
`git push`.

### Tests instrumentés

Ils tournent sur un émulateur ou un téléphone branché, sans serveur, et ne sont pas lancés
par `verifier.sh` :

```bash
./gradlew connectedDebugAndroidTest
# Une seule classe :
./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.lushi.citoyenne.MaintienSosTest
```

- `LoginActivityTest` et `MainNavigationTest` vérifient l'écran de connexion, les onglets
  et la confirmation du SOS activé au lecteur d'écran (TalkBack). Le test annule toujours
  la confirmation. `LoginActivityTest` est ignoré si une session est ouverte sur
  l'appareil, car l'écran de connexion passe alors directement à l'écran principal.
- `LocalisationSosTest` coupe la localisation de l'appareil, vérifie que le SOS reste
  inactif et que l'écran propose de l'activer, puis rétablit la localisation. Si le test
  est interrompu : `adb shell cmd location set-location-enabled true`.
- `MaintienSosTest` vérifie qu'un appui de moins de 3 s sur le SOS n'envoie rien, avec et
  sans animations, qu'un maintien de 3 s déclenche l'envoi, et qu'un bouton désactivé
  pendant le maintien annule l'envoi. Il modifie le réglage global
  `animator_duration_scale` de l'appareil, puis rétablit la valeur d'origine à la fin.
  Si le test est interrompu, rétablissez-la vous-même avec
  `adb shell settings delete global animator_duration_scale`.

Le lanceur `ServeurSimuleRunner` démarre un serveur HTTP simulé (MockWebServer) dans
l'appareil avant le premier test, et l'application lui adresse toutes ses requêtes. Aucun
test ne joint donc le serveur de `local.properties`, même si l'appareil garde une session
ouverte et connaît sa position. Le serveur simulé répond 503 à tout : un SOS déclenché
par un test s'affiche en erreur et n'est pas renvoyé plus tard. Cette redirection n'existe
qu'en debug. MQTT n'est pas simulé : si l'appareil garde une session ouverte,
l'application peut s'abonner au broker configuré, mais elle n'y publie rien.

Les tests n'utilisent pas Espresso, car son injection d'événements ne fonctionne pas sur
l'API 37.

## Sécurité

[`AUDIT.md`](AUDIT.md) contient l'audit de sécurité des trois dépôts (serveur, application
citoyen, application secouriste) et le suivi des corrections. Lisez-le avant toute mise en
service réelle. Pour signaler une faille : [SECURITY.md](SECURITY.md).

## État du projet

C'est un **prototype**, né d'un mémoire de licence (Université Nouveaux Horizons,
Lubumbashi, 2026). Testé sur émulateur et sur deux vrais téléphones en WiFi, **jamais sur
le réseau mobile congolais** ni dans une vraie urgence. Il n'est pas publié sur le Play
Store.

Je le partage pour qu'il puisse servir à d'autres. La présentation complète et la note sur
la méthode de travail sont dans le [README du serveur](https://github.com/davidfabkj12/alerte-geo-serveur#readme).

## Outils d'IA

Par honnêteté scientifique : des outils d'IA, Claude Code (Anthropic) et Codex (OpenAI), ont
aidé à écrire une partie du code, des tests et de la documentation de cette application, à
chercher des défauts, à lancer des essais sur émulateur et à rédiger des messages de commit et
des descriptions de PR. Les commits ne le signalent pas un par un. Je décide des changements,
je fusionne moi-même les PR et je réponds de l'ensemble. Le détail est dans la
[note sur la méthode](https://github.com/davidfabkj12/alerte-geo-serveur#readme) du serveur.

## Licence

[GNU AGPL v3](LICENSE). Les noms « Alerte Géo » et « Lushisure » et le logo ne sont pas
couverts par la licence : une version modifiée doit porter un autre nom.

© 2026 David Fabrizi
