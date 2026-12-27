package it.poliba.openurna.commission.nodes;

/**
 * One line of the list of the scrutineers shown to the commission.
 *
 * @param index  number of the scrutineer, from 1
 * @param status one of the values of an enum, for example {@link DkgStatus}
 */
public record NodeStatus<S>(int index, S status) {
}
