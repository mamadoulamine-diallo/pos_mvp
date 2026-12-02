# Initial Manager Bootstrap

## 1. Objectif

Le mécanisme de bootstrap permet de créer le premier gérant de PROJECT_POS lors d'une nouvelle installation.

Il répond aux exigences suivantes :

- Ne pas utiliser de compte administrateur prédéfini.
- Ne pas stocker de PIN en clair.
- Ne pas exposer d'endpoint public d'initialisation.
- Empêcher la création concurrente de plusieurs premiers gérants par le bootstrap.
- Permettre la récupération d'une invitation perdue ou expirée.

## 2. Architecture

Le bootstrap repose sur un profil Spring Boot dédié : `bootstrap`.

### Composants

| Composant | Responsabilité |
|---|---|
| BootstrapProperties | Configuration et validation des paramètres |
| InitialManagerBootstrapRunner | Orchestration de l'initialisation |
| InitialManagerSetupService | Création du premier gérant et récupération |
| MySqlNamedLock | Sérialisation des opérations de bootstrap |
| UserActivationService | Génération et renouvellement des invitations |
| UserActivationTokenRepository | Persistance des jetons |
| UserRepository | Persistance des utilisateurs |

Le profil bootstrap désactive le serveur web. Les composants HTTP incompatibles avec ce mode sont conditionnés au démarrage d'une application Servlet.

Après l'exécution du runner, le contexte Spring est fermé et la JVM s'arrête.

## 3. Prérequis

- Java 21.
- MySQL accessible.
- Base de données créée.
- Variables d'environnement de connexion configurées.
- Console interactive.
- Aucun gérant existant pour une première initialisation.

Variables de connexion :

- `POS_DB_URL`
- `POS_DB_USERNAME`
- `POS_DB_PASSWORD`

Les identifiants de connexion ne doivent pas être enregistrés dans le dépôt Git.

## 4. Première installation

Depuis le dossier `backend/`, générer le JAR :

```powershell
.\mvnw.cmd package
```

Configurer les paramètres :

```powershell
$env:POS_BOOTSTRAP_ACTION = "initialize"
$env:POS_BOOTSTRAP_MANAGER_NAME = "Nom du gerant"
$env:POS_BOOTSTRAP_MANAGER_EMAIL = "gerant@example.com"
```

Vérifier la base de données ciblée :

```powershell
$env:POS_DB_URL
```

Exécuter le bootstrap :

```powershell
$jar = Get-ChildItem .\target\*.jar |
    Select-Object -First 1

java -jar $jar.FullName --spring.profiles.active=bootstrap
```

En cas de succès, une invitation est affichée dans la console.

Le compte créé possède les caractéristiques suivantes :

- Rôle : GERANT.
- Statut : inactif.
- PIN : non défini.
- Invitation : valable 24 heures.

Le gérant devra définir son PIN lors de l'activation de son compte.

## 5. Récupération d'une invitation

En cas de perte ou d'expiration du jeton :

```powershell
$env:POS_BOOTSTRAP_ACTION = "recover"

java -jar $jar.FullName --spring.profiles.active=bootstrap
```

La récupération est autorisée uniquement lorsqu'il existe exactement un gérant, inactif et sans PIN.

Les anciennes invitations non consommées sont invalidées et une nouvelle invitation est générée.

Aucun utilisateur supplémentaire n'est créé.

## 6. Sécurité

### Protection des jetons

Les jetons sont générés à partir de 32 octets aléatoires issus de SecureRandom.

Seule leur empreinte SHA-256 est persistée dans la base de données.

Le jeton brut est communiqué dans la console et doit être conservé confidentiellement.

### Protection contre la concurrence

Un verrou nommé MySQL est acquis avant l'exécution de la transaction métier.

Le nom du verrou est construit à partir du nom de la base de données :

`<database>:initial_manager`

Le verrou est détenu par une connexion JDBC dédiée jusqu'à la fin de la transaction métier.

Le délai maximal d'acquisition est de 10 secondes.

Si le verrou ne peut pas être acquis, l'opération est interrompue.

### Atomicité

La création du gérant et celle de son invitation sont réalisées dans une même transaction.

En cas d'échec transactionnel, les modifications sont annulées.

## 7. Validation

Tests réalisés le 1er décembre 2026.

| Scénario | Résultat |
|---|---|
| Tests unitaires d'initialisation | OK |
| Tests unitaires de récupération | OK |
| Initialisation sur une base vierge | OK |
| Refus d'une deuxième initialisation | OK |
| Récupération d'une invitation | OK |
| Invalidation de l'ancien jeton | OK |
| Arrêt automatique du processus | OK |
| Dépassement du délai d'acquisition du verrou | OK |
| Absence de création en cas de verrou indisponible | OK |
| Deux initialisations lancées presque simultanément | OK |
| Unicité du gérant et du jeton après les deux lancements | OK |

Les tests réels ont été réalisés sur des bases isolées :

- `project_pos_bootstrap_test`
- `project_pos_concurrency_test`

## 8. Limites et améliorations futures

- Le verrou nommé est spécifique à MySQL.
- Le verrou protège les opérations qui respectent explicitement ce mécanisme.
- Le test manuel ne garantit pas un chevauchement effectif des sections critiques.
- La concurrence entre l'activation et le renouvellement d'une invitation nécessite une validation supplémentaire.
- La colonne `used_at` ne distingue pas la consommation de la révocation d'un jeton.
- La récupération identifie le gérant par son état et son rôle, sans marqueur spécifique d'origine.
- Les migrations du schéma devront être prises en charge ultérieurement par Flyway.
- La distribution automatisée des invitations par email ou SMS n'est pas encore implémentée.
- L'exposition du parcours d'activation via l'API REST reste à réaliser.

## 9. Décision d'architecture

Le bootstrap est volontairement séparé du fonctionnement web normal de PROJECT_POS.

La création du premier gérant relève d'une opération d'installation technique, et non d'une fonctionnalité publique de l'application.

Cette séparation réduit la surface d'exposition et évite l'introduction d'un endpoint d'initialisation accessible depuis le réseau.