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

## Tests

```bash
./verifier.sh
```

Lance les tests unitaires et construit l'APK de debug, comme la CI. Avec
`git config core.hooksPath .githooks`, le script tourne automatiquement avant chaque
`git push`.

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

## Licence

[GNU AGPL v3](LICENSE). Les noms « Alerte Géo » et « Lushisure » et le logo ne sont pas
couverts par la licence : une version modifiée doit porter un autre nom.

© 2026 David Fabrizi
