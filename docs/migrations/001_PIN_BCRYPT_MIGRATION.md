# Migration 001 — PIN vers BCrypt

**Date :** 30 novembre 2026  
**Branche :** v1-stabilisation  
**Statut :** terminée

## Objectif

Remplacer le stockage des PIN en clair par des hashes BCrypt et introduire une authentification basée sur l'identifiant utilisateur et un PIN à quatre chiffres.

## Opérations réalisées

- Sauvegarde préalable de la base MySQL.
- Ajout de la colonne `pin_hash`.
- Migration des PIN historiques avec BCrypt.
- Désactivation du compte possédant un PIN non conforme.
- Conservation des utilisateurs et de leur historique commercial.
- Suppression de la colonne `pin_code`.
- Suppression du programme temporaire `LegacyPinMigration.java`.

## Résultat

- 6 utilisateurs conservés.
- 5 PIN migrés.
- 1 compte désactivé en attente de réactivation.
- Aucun compte actif sans hash.

## Vérifications

- Démarrage Spring Boot réussi.
- Authentification avec un PIN migré réussie.
- Persistance de la session HTTP validée.
- Refus des identifiants incorrects : HTTP 401.
- Refus du compte désactivé : HTTP 401.
- Authentification fonctionnelle après suppression de `pin_code`.

## Sécurité

La sauvegarde historique contient des PIN en clair et doit être conservée dans un emplacement sécurisé, hors du dépôt Git.