package org.jetbrains.kotlin.fir.backend.generators

class CallAndReferenceGenerator(
    private val components: Fir2IrComponents,
    private val visitor: Fir2IrVisitor,
    private val conversionScope: Fir2IrConversionScope,
) : Fir2IrComponents by components {
    fun convertToIrAnnotation(annotation: FirAnnotation): IrExpression {
        val firConstructorSymbol = annotation.toResolvedCallableSymbol(session) as? FirConstructorSymbol
        val irAnnotation = if (firConstructorSymbol == null) IrErrorCallExpressionImpl() else IrAnnotationImplWithShape()
        return visitor.withAnnotationMode {
            val annotationCall = annotation.toAnnotationCall()
            irAnnotation
                .applyReceiversAndArguments(annotationCall, declarationSiteSymbol = firConstructorSymbol, explicitReceiverExpression = null)
                .applyTypeArgumentsWithTypealiasConstructorRemapping(firConstructorSymbol?.fir, annotationCall?.typeArguments.orEmpty())
                .filterOutErrorArgsInAnnotation(annotation !is FirAnnotationCall)
        }
    }

    private fun FirAnnotation.toAnnotationCall(): FirAnnotationCall? = this as? FirAnnotationCall

    fun IrExpression.applyReceiversAndArguments(
        statement: FirStatement?,
        declarationSiteSymbol: FirCallableSymbol<*>?,
        explicitReceiverExpression: IrExpression?,
        irAssignmentRhs: IrExpression? = null,
    ): IrExpression = this

    private fun IrExpression.applyTypeArgumentsWithTypealiasConstructorRemapping(
        callableFir: FirCallableDeclaration?,
        originalTypeArguments: List<FirTypeProjection>,
    ): IrExpression = this

    private fun IrExpression.filterOutErrorArgsInAnnotation(isJavaOrBinaryAnnotation: Boolean): IrExpression {
        if ((!configuration.skipBodies && !isJavaOrBinaryAnnotation) || this !is IrAnnotation) return this

        fun IrElement?.cleanUp(): Boolean = when (this) {
            is IrErrorExpression -> true
            is IrGetClass -> argument.type is IrErrorType
            is IrAnnotation -> {
                for ((index, expression) in arguments.withIndex()) {
                    if (expression.cleanUp()) arguments[index] = null
                }
                false
            }
            is IrVararg -> {
                elements.removeAll { it.cleanUp() }
                false
            }
            else -> false
        }

        this.cleanUp()
        return this
    }
}

interface Fir2IrComponents {
    val configuration: Fir2IrConfiguration
    val session: FirSession
}

class Fir2IrConfiguration(val skipBodies: Boolean)
class FirSession
class Fir2IrConversionScope

class Fir2IrVisitor {
    private var annotationMode = false

    internal inline fun <T> withAnnotationMode(enableAnnotationMode: Boolean = true, block: () -> T): T {
        val oldAnnotationMode = annotationMode
        annotationMode = enableAnnotationMode
        try {
            return block()
        } finally {
            annotationMode = oldAnnotationMode
        }
    }
}

interface FirStatement
abstract class FirAnnotation : FirStatement {
    abstract fun toResolvedCallableSymbol(session: FirSession): FirCallableSymbol<*>?
}
abstract class FirAnnotationCall : FirAnnotation() {
    abstract val typeArguments: List<FirTypeProjection>
}
class FirTypeProjection
open class FirCallableDeclaration
class FirConstructor : FirCallableDeclaration()
open class FirCallableSymbol<D : FirCallableDeclaration>(val fir: D)
class FirConstructorSymbol(fir: FirConstructor) : FirCallableSymbol<FirConstructor>(fir)

interface IrElement
interface IrType
class IrErrorType : IrType
open class IrExpression(val type: IrType? = null) : IrElement
open class IrErrorExpression : IrExpression()
class IrErrorCallExpressionImpl : IrErrorExpression()
open class IrAnnotation(val arguments: MutableList<IrExpression?> = mutableListOf()) : IrExpression()
class IrAnnotationImplWithShape : IrAnnotation()
class IrGetClass(val argument: IrExpression) : IrExpression()
class IrVararg(val elements: MutableList<IrExpression>) : IrExpression()
