# PROJECT_POS — API Testing

## Objectif

Cette collection Postman permet de tester le comportement HTTP de l'API REST de PROJECT_POS V1 et de détecter les régressions.

## Prérequis

- Postman.
- Backend Spring Boot démarré sur le port 8080.
- Base MySQL configurée.
- Un compte gérant actif avec un PIN valide.
- Un compte inactif.

## Installation

1. Importer la collection `PROJECT_POS_API_V1.postman_collection.json` dans Postman.
2. Créer un environnement local nommé `PROJECT_POS — Local`.
3. Configurer les variables suivantes :

| Variable | Description |
|---|---|
| baseUrl | http://localhost:8080/api/v1 |
| csrfToken | Vide, renseignée automatiquement |
| managerId | Identifiant d'un gérant actif |
| managerPin | PIN du gérant |
| sellerId | Identifiant d'un vendeur actif |
| sellerPin | PIN du vendeur |
| inactiveUserId | Identifiant d'un utilisateur inactif |

4. Sélectionner l'environnement.
5. Vérifier qu'aucune ancienne session authentifiée n'est ouverte.

## Tests disponibles

### 01 — Authentication

| Scénario | Statut attendu |
|---|---|
| Get CSRF Token | 200 |
| Unauthenticated Access | 401 |
| Login Invalid PIN | 401 |
| Login Inactive User | 401 |
| Login Valid Credentials | 200 |
| Get Current User | 200 |
| Logout | 204 |
| Access After Logout | 401 |

La collection utilise les cookies de session HTTP et récupère automatiquement le jeton CSRF.

Les requêtes doivent être exécutées dans l'ordre défini.

Le PIN incorrect utilisé dans le scénario négatif doit être différent du véritable PIN du compte testé.

## Exécution

Utiliser le Collection Runner de Postman pour exécuter le dossier Authentication.

Résultats de validation du 2 décembre 2026 :

- 8 scénarios HTTP.
- 14 tests automatisés par itération.
- 3 itérations consécutives validées.
- 24 requêtes HTTP exécutées.
- 42 tests réussis.
- Aucun test échoué.

## Sécurité

Ne jamais versionner :

- Les véritables PIN.
- Les identifiants de session.
- Les jetons CSRF.
- Les jetons d'activation.
- Les identifiants de connexion MySQL.

Seul l'environnement modèle, dépourvu de données confidentielles, doit être versionné.

## Limites actuelles

Les tests dépendent de comptes préexistants dans la base locale.

La préparation automatique des données de test et l'intégration dans une pipeline CI/CD seront réalisées ultérieurement.

Cette collection sera enrichie progressivement avec les tests des autres modules métier et des autorisations par rôle.