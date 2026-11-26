annotation class FirExtensionApiInternals
interface FirSessionComponent
interface PluginTypeResolver
class FirClassSymbol<T>

// TODO(KT-91604): collapse abstraction when semantics and resolve modules are reorganized.
@FirExtensionApiInternals
abstract class PluginTypeResolverFactory : FirSessionComponent {
    abstract fun getTypeResolver(klass: FirClassSymbol<*>): PluginTypeResolver?
}
