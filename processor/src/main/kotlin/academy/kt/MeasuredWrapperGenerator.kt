package academy.kt

import com.google.devtools.ksp.getConstructors
import com.google.devtools.ksp.processing.*
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSFunctionDeclaration
import com.google.devtools.ksp.validate
import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ksp.toClassName
import com.squareup.kotlinpoet.ksp.toTypeName
import com.squareup.kotlinpoet.ksp.writeTo

/**
 * Генератор классов-обёрток для измерения времени выполнения методов
 *
 * @property codeGenerator Генератор кода для создания исходных файлов
 * @property logger Логгер для отладочной информации
 */
class MeasuredWrapperGenerator(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger
) : SymbolProcessor {

    /**
     * Находит все функции, помеченные аннотацией @Measured,
     * и для каждого класса запускает генерацию [generateMeasuredClass]
     *
     * @param resolver Резолвер для получения информации о символах
     * @return список необработанных символов (всегда пустой)
     */
    override fun process(resolver: Resolver): List<KSAnnotated> {
        val symbols = resolver.getSymbolsWithAnnotation("academy.kt.Measured")
            .filterIsInstance<KSFunctionDeclaration>()
            .filter { it.validate() }
            .filter { !it.isConstructor() }
            .toList()

        logger.info("Found ${symbols.size} measured methods: ${symbols.map { it.simpleName.asString() }}")

        if (symbols.isEmpty()) {
            return emptyList()
        }

        symbols.groupBy { it.parentDeclaration as KSClassDeclaration }
            .forEach { (classDecl, methods) ->
                logger.info("Generating Measured class for ${classDecl.simpleName.asString()} with methods: ${methods.map { it.simpleName.asString() }}")
                generateMeasuredClass(classDecl, methods)
            }

        return emptyList()
    }

    /**
     * Генерирует класс-обёртку для измерения времени выполнения методов
     *
     * Создает класс с именем "Measured[OriginalClassName]", который содержит:
     * - Конструкторы, делегирующие создание исходному классу
     * - Методы с измерением времени выполнения для каждого помеченного метода
     *
     * @param classDecl Объявление исходного класса
     * @param measuredMethods Список методов, для которых нужно измерить время выполнения
     */
    private fun generateMeasuredClass(
        classDecl: KSClassDeclaration,
        measuredMethods: List<KSFunctionDeclaration>
    ) {
        val packageName = classDecl.packageName.asString()
        val className = classDecl.simpleName.asString()
        val measuredName = "Measured$className"

        val wrapperClassName = classDecl.toClassName()

        val classBuilder = TypeSpec.classBuilder(measuredName)
            .primaryConstructor(
                FunSpec.constructorBuilder()
                    .addParameter("wrapper", wrapperClassName)
                    .build()
            )
            .addProperty(
                PropertySpec.builder("wrapper", wrapperClassName)
                    .initializer("wrapper")
                    .build()
            )

        // ==== Генерация делегирующих конструкторов ====
        classDecl.getConstructors().forEach { ctor ->
            val ctorBuilder = FunSpec.constructorBuilder()

            val paramNames = mutableListOf<String>()
            ctor.parameters.forEachIndexed { i, param ->
                val name = param.name?.asString() ?: "param$i"
                val typeName = param.type.toTypeName()
                ctorBuilder.addParameter(name, typeName)
                paramNames.add(name)
            }

            // Конструктор вызывает this(TokenService(...))
            val call = CodeBlock.of("%T(${paramNames.joinToString(", ")})", wrapperClassName)
            ctorBuilder.callThisConstructor(call)

            classBuilder.addFunction(ctorBuilder.build())
        }

        // ==== Генерация методов ====
        measuredMethods.forEach { method ->
            val funBuilder = FunSpec.builder(method.simpleName.asString())
                .returns(method.returnType!!.toTypeName())

            val paramNames = mutableListOf<String>()
            method.parameters.forEachIndexed { i, param ->
                val name = param.name?.asString() ?: "param$i"
                val typeName = param.type.toTypeName()
                funBuilder.addParameter(name, typeName)
                paramNames.add(name)
            }

            val body = CodeBlock.builder()
                .addStatement("val before = %T.currentTimeMillis()", System::class)
                .addStatement(
                    "val value = wrapper.%L(%L)",
                    method.simpleName.asString(),
                    paramNames.joinToString(", ")
                )
                .addStatement("val after = %T.currentTimeMillis()", System::class)
                .addStatement("println(\"${method.simpleName.asString()} from $className took ${'$'}{after-before} ms\")")
                .addStatement("return value")
                .build()

            funBuilder.addCode(body)

            classBuilder.addFunction(funBuilder.build())
        }

        val fileSpec = FileSpec.builder(packageName, measuredName)
            .addType(classBuilder.build())
            .build()

        fileSpec.writeTo(codeGenerator, Dependencies(false))
    }

    /**
     * Проверяет, является ли функция конструктором
     */
    private fun KSFunctionDeclaration.isConstructor(): Boolean {
        return this.simpleName.asString() == "<init>"
    }
}