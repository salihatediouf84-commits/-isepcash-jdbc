package sn.isep.place_marche.util;

import java.sql.Connection;
import java.sql.SQLException;

@FunctionalInterface
public interface ConnexionProvider {
    Connection ouvrir() throws SQLException;
}
