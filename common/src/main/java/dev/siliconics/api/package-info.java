/**
 * The public API of Siliconics, for addons and integrations.
 *
 * <p>Only the types in this package are stable, except {@link dev.siliconics.api.Fire}, which the mod uses to
 * report events and which addons must not call. Every other package of the mod is internal and may change in any
 * release without notice. Within this package, a public type or method keeps its name, arguments and meaning for as
 * long as {@link dev.siliconics.api.SiliconicsApi#VERSION} keeps its major number. New methods may be added in a minor
 * version.
 *
 * <p>Thread rules: call everything here from the server thread, unless a method says otherwise. Methods that read or
 * change a network check this and throw {@link java.lang.IllegalStateException} on any other thread. Listeners of
 * {@link dev.siliconics.api.SiliconicsEvents} are called on the server thread.
 *
 * <p>Amounts are {@code long}. Items count one each; fluids and gases count in thousandths of a bucket.
 */
package dev.siliconics.api;
