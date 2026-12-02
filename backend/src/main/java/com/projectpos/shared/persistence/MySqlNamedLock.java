
package com.projectpos.shared.persistence;

import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import java.sql.DriverManager;
import org.springframework.context.annotation.Profile;

@Component
@Profile("bootstrap")
public class MySqlNamedLock {

    private final DataSourceProperties dataSourceProperties;

    public MySqlNamedLock(
            DataSourceProperties dataSourceProperties
    ) {
        this.dataSourceProperties = dataSourceProperties;
    }


    public <T> T execute(
            String lockName,
            int timeoutSeconds,
            Supplier<T> action
    ) {
        try (Connection connection = DriverManager.getConnection(
                dataSourceProperties.determineUrl(),
                dataSourceProperties.determineUsername(),
                dataSourceProperties.determinePassword()
        )) {

            String resolvedName = resolveLockName(connection, lockName);

            acquire(connection, resolvedName, timeoutSeconds);

            T result;

            try {
                result = action.get();
            } catch (RuntimeException | Error e) {
                try {
                    release(connection, resolvedName);
                } catch (SQLException releaseException) {
                    e.addSuppressed(releaseException);
                }

                throw e;
            }

            release(connection, resolvedName);

            return result;

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Erreur lors du verrouillage MySQL", e
            );
        }
    }


    private void acquire(
            Connection connection,
            String lockName,
            int timeoutSeconds
    ) throws SQLException {

        String sql = "SELECT GET_LOCK(?, ?)";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, lockName);
            statement.setInt(2, timeoutSeconds);

            try (ResultSet result = statement.executeQuery()) {

                if (!result.next() || result.getInt(1) != 1) {
                    throw new IllegalStateException(
                            "Impossible d'acquérir le verrou : "
                                    + lockName
                    );
                }
            }
        }
    }

    private void release(
            Connection connection,
            String lockName
    ) throws SQLException {

        String sql = "SELECT RELEASE_LOCK(?)";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, lockName);

            try (ResultSet result = statement.executeQuery()) {

                if (!result.next() || result.getInt(1) != 1) {
                    throw new SQLException(
                            "Impossible de libérer le verrou : "
                                    + lockName
                    );
                }
            }
        }
    }


    private String resolveLockName(
            Connection connection,
            String lockName
    ) throws SQLException {

        String databaseName = connection.getCatalog();

        if (databaseName == null || databaseName.isBlank()) {
            throw new IllegalStateException(
                    "Aucune base de données sélectionnée"
            );
        }

        String resolvedName = databaseName + ":" + lockName;

        if (resolvedName.length() > 64) {
            throw new IllegalArgumentException(
                    "Le nom du verrou dépasse 64 caractères"
            );
        }

        return resolvedName;
    }

}
