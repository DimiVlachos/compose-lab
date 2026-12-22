package dev.dimvlachos.lab.architecture

import com.lemonappdev.konsist.api.verify.assertFalse
import org.junit.Test

class FeatureBoundaryKonsistTest {

    @Test
    fun `core never imports a feature package or App`() {
        labScope()
            .files
            .filter {
                it.packagee?.name.orEmpty().let { p ->
                    p == "dev.dimvlachos.lab.core" || p.startsWith("dev.dimvlachos.lab.core.")
                }
            }
            .assertFalse { file ->
                file.imports.any { import ->
                    val name = import.name
                    name.startsWith("dev.dimvlachos.lab.catalog.") ||
                        name == "dev.dimvlachos.lab.catalog" ||
                        name.startsWith("dev.dimvlachos.lab.demo.") ||
                        name == "dev.dimvlachos.lab.demo" ||
                        name.startsWith("dev.dimvlachos.lab.navbardemo.") ||
                        name == "dev.dimvlachos.lab.navbardemo" ||
                        name.startsWith("dev.dimvlachos.lab.gallerydemo.") ||
                        name == "dev.dimvlachos.lab.gallerydemo" ||
                        name.startsWith("dev.dimvlachos.lab.bookdemo.") ||
                        name == "dev.dimvlachos.lab.bookdemo" ||
                        name.startsWith("dev.dimvlachos.lab.fogdemo.") ||
                        name == "dev.dimvlachos.lab.fogdemo" ||
                        name.startsWith("dev.dimvlachos.lab.planedemo.") ||
                        name == "dev.dimvlachos.lab.planedemo" ||
                        name.startsWith("dev.dimvlachos.lab.pullcorddemo.") ||
                        name == "dev.dimvlachos.lab.pullcorddemo" ||
                        name.startsWith("dev.dimvlachos.lab.magnetdemo.") ||
                        name == "dev.dimvlachos.lab.magnetdemo" ||
                        name.startsWith("dev.dimvlachos.lab.fishingdemo.") ||
                        name == "dev.dimvlachos.lab.fishingdemo" ||
                        name.startsWith("dev.dimvlachos.lab.popupdemo.") ||
                        name == "dev.dimvlachos.lab.popupdemo" ||
                        name.startsWith("dev.dimvlachos.lab.typewriterdemo.") ||
                        name == "dev.dimvlachos.lab.typewriterdemo" ||
                        name.startsWith("dev.dimvlachos.lab.smokedemo.") ||
                        name == "dev.dimvlachos.lab.smokedemo" ||
                        name.startsWith("dev.dimvlachos.lab.snowglobedemo.") ||
                        name == "dev.dimvlachos.lab.snowglobedemo" ||
                        name.startsWith("dev.dimvlachos.lab.cardfiledemo.") ||
                        name == "dev.dimvlachos.lab.cardfiledemo" ||
                        name.startsWith("dev.dimvlachos.lab.bookshelfdemo.") ||
                        name == "dev.dimvlachos.lab.bookshelfdemo" ||
                        name.startsWith("dev.dimvlachos.lab.pianorolldemo.") ||
                        name == "dev.dimvlachos.lab.pianorolldemo" ||
                        name == "dev.dimvlachos.lab.App"
                }
            }
    }

    @Test
    fun `core presentation components never imports core demo`() {
        labScope()
            .files
            .filter {
                val p = it.packagee?.name.orEmpty()
                p == "dev.dimvlachos.lab.core.presentation.components" ||
                    p.startsWith("dev.dimvlachos.lab.core.presentation.components.")
            }
            .assertFalse { file ->
                file.imports.any { import ->
                    import.name == "dev.dimvlachos.lab.core.demo" ||
                        import.name.startsWith("dev.dimvlachos.lab.core.demo.")
                }
            }
    }
}
