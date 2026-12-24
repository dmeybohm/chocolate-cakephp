package com.daveme.chocolateCakePHP.cell

/**
 * A template to create for a missing cell, or to leave alone, at a project-relative path.
 */
data class TemplateChoice(val path: String, val create: Boolean)

/**
 * The files to create for a missing cell, at project-relative paths.
 */
data class CreateCellChoices(val classPath: String, val templates: List<TemplateChoice>) {

    /**
     * The problems with these choices for [missingCell], where [fileExists] says whether a
     * project-relative path names a file.
     */
    fun problems(missingCell: MissingCell, fileExists: (String) -> Boolean): List<CreateCellProblem> {
        val problems = mutableListOf<CreateCellProblem>()
        val classPath = classPath.trim()
        when {
            classPath.isEmpty() ->
                problems += CreateCellProblem(CreateCellField.Class, "Enter the path of the cell class", isError = true)
            fileExists(classPath) ->
                problems += CreateCellProblem(
                    CreateCellField.Class,
                    "A file already exists at this path",
                    isError = true,
                )
            classPath != missingCell.classPath ->
                problems += CreateCellProblem(
                    CreateCellField.Class,
                    "The class is in namespace ${missingCell.classNamespace}, so it may not be loaded from this path",
                    isError = false,
                )
        }
        templates.forEachIndexed { index, template ->
            if (!template.create || missingCell.templates.getOrNull(index)?.exists == true) {
                return@forEachIndexed
            }
            val path = template.path.trim()
            when {
                path.isEmpty() ->
                    problems += CreateCellProblem(
                        CreateCellField.Template(index),
                        "Enter the path of the template",
                        isError = true,
                    )
                fileExists(path) ->
                    problems += CreateCellProblem(
                        CreateCellField.Template(index),
                        "A file already exists at this path",
                        isError = true,
                    )
            }
        }
        return problems
    }

    companion object {
        /**
         * The class and each template that does not exist yet, at their default paths.
         */
        fun defaultsOf(missingCell: MissingCell): CreateCellChoices =
            CreateCellChoices(
                missingCell.classPath,
                missingCell.templates.map { TemplateChoice(it.path, create = !it.exists) },
            )
    }
}

/**
 * A field of the create cell choices.
 */
sealed interface CreateCellField {
    object Class : CreateCellField
    data class Template(val index: Int) : CreateCellField
}

/**
 * Something wrong with a field of the create cell choices: an error, which keeps them from
 * being applied, or a warning, which does not.
 */
data class CreateCellProblem(val field: CreateCellField, val message: String, val isError: Boolean)
