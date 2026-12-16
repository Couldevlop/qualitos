package com.openlab.qualitos.iot.offboarding.infrastructure;

import com.openlab.qualitos.iot.offboarding.application.IotOffboardingService;
import com.openlab.qualitos.iot.offboarding.application.OffboardingFailedException;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.io.ByteArrayOutputStream;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Les échecs de la base se disent : l'adaptateur ne rend jamais un export ou un
 * effacement partiel comme s'il avait abouti. Le chemin nominal se vérifie sur
 * un vrai PostgreSQL ({@link JdbcIotTenantDataOnPostgresTest}).
 */
class JdbcIotTenantDataTest {

    private static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static DataSource unreachable() throws SQLException {
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenThrow(new SQLException("connexion refusée"));
        return ds;
    }

    @Test
    void an_unreachable_database_fails_every_operation_loudly() throws SQLException {
        JdbcIotTenantData data = new JdbcIotTenantData(unreachable());

        assertThatThrownBy(() -> data.writeExport(TENANT, new ByteArrayOutputStream()))
                .isInstanceOf(OffboardingFailedException.class).hasMessageContaining("export");
        assertThatThrownBy(() -> data.erase(TENANT))
                .isInstanceOf(OffboardingFailedException.class).hasMessageContaining("effacement");
        assertThatThrownBy(data::refreshAggregates)
                .isInstanceOf(OffboardingFailedException.class).hasMessageContaining("iot_telemetry_hourly");
    }

    @Test
    void a_failure_during_erasure_rolls_the_transaction_back() throws SQLException {
        Connection c = mock(Connection.class);
        when(c.prepareStatement(anyString())).thenThrow(new SQLException("catalogue illisible"));
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenReturn(c);

        assertThatThrownBy(() -> new JdbcIotTenantData(ds).erase(TENANT))
                .isInstanceOf(OffboardingFailedException.class);
        verify(c).setAutoCommit(false);
        verify(c).rollback();
    }

    @Test
    void the_aggregate_is_refreshed_only_when_it_exists() throws SQLException {
        Connection c = mock(Connection.class);
        Statement st = mock(Statement.class);
        ResultSet rs = mock(ResultSet.class);
        when(c.createStatement()).thenReturn(st);
        when(st.executeQuery(anyString())).thenReturn(rs);
        when(rs.next()).thenReturn(true);
        when(rs.getBoolean(1)).thenReturn(true);
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenReturn(c);

        assertThat(new JdbcIotTenantData(ds).refreshAggregates()).isTrue();
        verify(st).execute("CALL refresh_continuous_aggregate('iot_telemetry_hourly', NULL, NULL)");
        verify(c).setAutoCommit(true);
    }

    @Test
    void the_bean_configuration_wires_a_plain_service() throws SQLException {
        OffboardingBeanConfiguration config = new OffboardingBeanConfiguration();
        IotOffboardingService service = config.iotOffboardingService(config.iotTenantDataPort(unreachable()));

        assertThat(service).isNotNull();
    }
}
