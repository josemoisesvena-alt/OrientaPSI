
package com.orientapsi.dao;

import com.orientapsi.config.ConexionBD;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.LocalTime;

import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HorarioDAOTest {

    private final HorarioDAO horarioDAO = new HorarioDAO();

    // 1. Validar campos obligatorios
    @Test
    void debeRechazarCamposVacios() {

        String resultado = horarioDAO.registrarHorarioSeguro(
                0,
                LocalDate.now().plusDays(2),
                LocalTime.of(10, 0),
                LocalTime.of(11, 0),
                "PRESENCIAL"
        );

        assertEquals("campos", resultado);
    }

    // 2. Validar fechas anteriores
    @Test
    void debeRechazarFechaPasada() {

        String resultado = horarioDAO.registrarHorarioSeguro(
                1,
                LocalDate.now().minusDays(1),
                LocalTime.of(10, 0),
                LocalTime.of(11, 0),
                "PRESENCIAL"
        );

        assertEquals("fecha", resultado);
    }

    // 3. Validar horas incorrectas
    @Test
    void debeRechazarHorasIncorrectas() {

        String resultado = horarioDAO.registrarHorarioSeguro(
                1,
                LocalDate.now().plusDays(2),
                LocalTime.of(11, 0),
                LocalTime.of(10, 0),
                "PRESENCIAL"
        );

        assertEquals("horas", resultado);
    }

    // 4. Validar modalidad
    @Test
    void debeRechazarModalidadIncorrecta() {

        String resultado = horarioDAO.registrarHorarioSeguro(
                1,
                LocalDate.now().plusDays(2),
                LocalTime.of(10, 0),
                LocalTime.of(11, 0),
                "INVALIDA"
        );

        assertEquals("modalidad", resultado);
    }

    // 5. Validar cruce con parámetros incorrectos
    @Test
    void debeDetectarParametrosInvalidosEnCruce() {

        boolean resultado = horarioDAO.existeCruceHorario(
                0,
                LocalDate.now(),
                LocalTime.of(11, 0),
                LocalTime.of(10, 0)
        );

        assertTrue(resultado);
    }

    // 6. Comprobar registro exitoso simulando JDBC con Mockito
    @Test
    void debeRegistrarHorarioCorrectamente() throws Exception {

        Connection conexion = mock(Connection.class);

        PreparedStatement psBloqueo = mock(PreparedStatement.class);
        PreparedStatement psCruce = mock(PreparedStatement.class);
        PreparedStatement psInsertar = mock(PreparedStatement.class);

        ResultSet rsBloqueo = mock(ResultSet.class);
        ResultSet rsCruce = mock(ResultSet.class);

        when(conexion.getAutoCommit()).thenReturn(true);

        when(conexion.prepareStatement(anyString()))
                .thenReturn(psBloqueo, psCruce, psInsertar);

        when(psBloqueo.executeQuery()).thenReturn(rsBloqueo);
        when(rsBloqueo.next()).thenReturn(true);

        when(psCruce.executeQuery()).thenReturn(rsCruce);
        when(rsCruce.next()).thenReturn(true);
        when(rsCruce.getInt(1)).thenReturn(0);

        when(psInsertar.executeUpdate()).thenReturn(1);

        try (MockedStatic<ConexionBD> conexionMock =
                     mockStatic(ConexionBD.class)) {

            conexionMock.when(ConexionBD::getConexion)
                    .thenReturn(conexion);

            String resultado = horarioDAO.registrarHorarioSeguro(
                    1,
                    LocalDate.now().plusDays(5),
                    LocalTime.of(10, 0),
                    LocalTime.of(11, 0),
                    "PRESENCIAL"
            );

            assertEquals("success", resultado);

            verify(conexion).commit();

            verify(conexion).setAutoCommit(false);
            verify(conexion).setAutoCommit(true);

            verify(psInsertar).executeUpdate();
        }
    }
}
