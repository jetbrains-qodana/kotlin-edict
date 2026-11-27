package org.jetbrains.kotlin.backend.jvm.lower

import org.jetbrains.kotlin.backend.common.ClassLoweringPass
import org.jetbrains.kotlin.backend.common.FileLoweringPass
import org.jetbrains.kotlin.backend.common.ModuleLoweringPass
import org.jetbrains.kotlin.backend.jvm.*
import org.jetbrains.kotlin.backend.jvm.ir.fileParent
import org.jetbrains.kotlin.config.JvmAnalysisFlags
import org.jetbrains.kotlin.descriptors.impl.EmptyPackageFragmentDescriptor
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.builders.declarations.buildClass
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.declarations.impl.IrFileImpl
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.expressions.impl.IrClassReferenceImpl
import org.jetbrains.kotlin.ir.util.*
import org.jetbrains.kotlin.ir.visitors.*

internal class GenerateMultifileFacades(private val context: JvmBackendContext) : ModuleLoweringPass {
    override fun lower(irModule: IrModuleFragment) {
        // Avoid two full-module IR traversals when there are no multifile facades to generate.
        if (context.multifileFacadesToAdd.isEmpty()) return

        val functionDelegates = mutableMapOf<IrSimpleFunction, IrSimpleFunction>()
        val shouldGeneratePartHierarchy = context.config.languageVersionSettings.getFlag(JvmAnalysisFlags.inheritMultifileParts)
        irModule.files.addAll(generateMultifileFacades(irModule, context, shouldGeneratePartHierarchy, functionDelegates))
        UpdateFunctionCallSites(functionDelegates).lower(irModule)
        UpdateConstantFacadePropertyReferences(context, shouldGeneratePartHierarchy).lower(irModule)
        context.multifileFacadesToAdd.clear()
        for ((member, newMember) in functionDelegates) {
            newMember.multifileFacadePartMember = member
        }
    }
}

private fun generateMultifileFacades(
    module: IrModuleFragment,
    context: JvmBackendContext,
    shouldGeneratePartHierarchy: Boolean,
    functionDelegates: MutableMap<IrSimpleFunction, IrSimpleFunction>,
): List<IrFile> = context.multifileFacadesToAdd.map { (jvmClassName, unsortedPartClasses) ->
    val partClasses = unsortedPartClasses.sortedBy(IrClass::name)
    val kotlinPackageFqName = partClasses.first().fqNameWhenAvailable!!.parent()
    val fileEntry = MultifileFacadeFileEntry(jvmClassName, partClasses.map(IrClass::fileParent))
    val file = IrFileImpl(fileEntry, EmptyPackageFragmentDescriptor(module.descriptor, kotlinPackageFqName), module)
    val facadeClass = context.irFactory.buildClass {
        name = jvmClassName.fqNameForTopLevelClassMaybeWithDollars.shortName()
    }.apply {
        parent = file
        createThisReceiverParameter()
        origin = IrDeclarationOrigin.JVM_MULTIFILE_CLASS
    }
    file.declarations.add(facadeClass)
    for (partClass in partClasses) {
        partClass.multifileFacadeForPart = jvmClassName
        partClass.multifileFacadeClassForPart = facadeClass
    }
    file
}

private class UpdateFunctionCallSites(
    private val functionDelegates: MutableMap<IrSimpleFunction, IrSimpleFunction>,
) : IrVisitor<Unit, IrFunction?>(), FileLoweringPass {
    override fun lower(irFile: IrFile) {
        irFile.acceptChildren(this, null)
    }

    override fun visitElement(element: IrElement, data: IrFunction?) {
        element.acceptChildren(this, data)
    }

    override fun visitFunction(declaration: IrFunction, data: IrFunction?): Unit =
        super.visitFunction(declaration, declaration)

    override fun visitCall(expression: IrCall, data: IrFunction?) {
        expression.acceptChildren(this, data)
        if (data == null || !data.isMultifileBridge()) {
            functionDelegates[expression.symbol.owner]?.let { expression.symbol = it.symbol }
        }
    }
}

private class UpdateConstantFacadePropertyReferences(
    private val context: JvmBackendContext,
    private val shouldGeneratePartHierarchy: Boolean,
) : ClassLoweringPass {
    override fun lower(irClass: IrClass) {
        if (irClass.origin != JvmLoweredDeclarationOrigin.GENERATED_PROPERTY_REFERENCE &&
            irClass.origin != JvmLoweredDeclarationOrigin.FUNCTION_REFERENCE_IMPL
        ) return
        val declaration = when (val callableReference = irClass.attributeOwnerId) {
            is IrRichPropertyReference -> callableReference.reflectionTargetSymbol?.owner as? IrProperty
            is IrRichFunctionReference -> callableReference.reflectionTargetSymbol?.owner
            else -> null
        } ?: return
        val parent = declaration.parent as? IrClass ?: return
        val facadeClass = parent.multifileFacadeClassForPart ?: return
        if (!shouldGeneratePartHierarchy &&
            !(declaration is IrProperty && declaration.backingField?.shouldMoveToFacade() == true)
        ) return
        irClass.transformChildrenVoid(object : IrElementTransformerVoid() {
            override fun visitClass(declaration: IrClass): IrStatement = declaration
            override fun visitClassReference(expression: IrClassReference): IrExpression = IrClassReferenceImpl(
                expression.startOffset, expression.endOffset, facadeClass.defaultType, facadeClass.symbol, facadeClass.defaultType
            )
        })
    }
}

private fun IrField.shouldMoveToFacade(): Boolean {
    val property = correspondingPropertySymbol?.owner
    return property != null && property.isConst && !org.jetbrains.kotlin.descriptors.DescriptorVisibilities.isPrivate(visibility)
}
