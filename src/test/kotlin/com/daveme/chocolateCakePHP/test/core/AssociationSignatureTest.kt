package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.model.AssociatedTableTypeProvider.Companion.associationBySignature
import com.daveme.chocolateCakePHP.model.AssociatedTableTypeProvider.Companion.associationToComplete
import com.daveme.chocolateCakePHP.model.AssociatedTableTypeProvider.Companion.signatureOf
import com.daveme.chocolateCakePHP.model.AssociatedTableTypeProvider.DeferredAssociation
import com.daveme.chocolateCakePHP.test.BaseTestCase

class AssociationSignatureTest : BaseTestCase() {

    // Each with the signature PhpStorm has been given for it:
    private val signatures = mapOf(
        DeferredAssociation.InChain(
            "Movies",
            "#S\\App\\Controller\\MovieController|\\App\\Controller\\MovieController"
        ) to "#\u8317.v1.Movies.#S\\App\\Controller\\MovieController|\\App\\Controller\\MovieController\u8301",
        DeferredAssociation.OfTable(
            "Reviews",
            "#P#S\\App\\Controller\\ReviewController.Movies|" +
                "#\u8312c\\App\\Controller\\ReviewController\u8312Movies"
        ) to "#\u8317.v2.Reviews.#P#S\\App\\Controller\\ReviewController.Movies|" +
            "#\u8312c\\App\\Controller\\ReviewController\u8312Movies\u8301",
        DeferredAssociation.OfThis(
            "Authors",
            "\\App\\Model\\Table\\ReviewsTable"
        ) to "#\u8317.v3.Authors.\\App\\Model\\Table\\ReviewsTable",
    )

    fun `test each format is written as its signature`() {
        signatures.forEach { (association, signature) ->
            assertEquals(signature, signatureOf(association))
        }
    }

    fun `test each format is read back as complete is given it`() {
        signatures.forEach { (association, signature) ->
            assertEquals(association, associationToComplete(signature))
        }
    }

    fun `test each format is read back as getBySignature is given it`() {
        signatures.forEach { (association, signature) ->
            assertEquals(association, associationBySignature(signature.removePrefix("#\u8317")))
        }
    }

    fun `test a receiver signature keeps its dots`() {
        val association = DeferredAssociation.InChain("Movies", "#C\\App\\Model\\Table\\MoviesTable.Articles")
        assertEquals(association, associationToComplete(signatureOf(association)))
    }

    fun `test a chain cut off after the name has no receiver`() {
        assertEquals(DeferredAssociation.InChain("Movies", ""), associationToComplete("#\u8317.v1.Movies"))
    }

    fun `test what is not a signature of the provider is not read`() {
        assertNull(associationToComplete(""))
        assertNull(associationToComplete("#\u8317"))
        assertNull(associationToComplete("#\u8317.v1"))
        assertNull(associationToComplete("#\u8317.v4.Movies.\\App\\Model\\Table\\MoviesTable"))
        assertNull(associationBySignature(""))
        assertNull(associationBySignature(".v2.Movies"))
        assertNull(associationBySignature(".v2.Movies.#C\\App\\Model\\Table\\MoviesTable"))
        assertNull(associationBySignature(".v2.Movies.\u8301"))
    }
}
