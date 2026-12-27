package it.poliba.openurna.bulletin;

/**
 * Component that wrote an entry.
 *
 * @param name      for example {@code ballot-box-1}
 * @param signature its signature on the entry, empty in the local tests
 */
record AuthenticatedSender(String name, String signature) {
}