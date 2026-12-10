package bsd.core
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.*
import java.math.BigDecimal

class AlternativesTest {
    @Test fun refreshBothPricesAndRejectUnsafe()=runBlocking {
        val product=Product("A","Test","500ml",provenance=listOf("fixture"))
        val calls=mutableListOf<String>()
        val prices=object:PricePort{
            override suspend fun refresh(productId:String,market:PurchaseMarket,runId:String):Quote {
                calls.add(productId)
                val original=productId==product.id
                return Quote(productId,"https://example.org",market.currency,market.country,BigDecimal(if(original)"1000" else "1200"),BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal(if(original)"0.5" else "0.75"),true,true,runId,1,true)
            }
        }
        val discovery=object:AlternativePort{
            override suspend fun discover(product:Product,assumedPurpose:String,market:PurchaseMarket)=listOf(
                Candidate("B",true,true,true,true,true,false,1,"different size"),
                Candidate("unsafe",false,true,true,true,true,false,99,"unsafe"))
        }
        val result=AlternativeFinder(prices,discovery).find(product,"purpose",PurchaseMarket("HU","HUF"),"fixture-run")
        assertEquals(listOf(product.id,"B"),calls)
        assertEquals(0,result.single().percent.compareTo(BigDecimal("20")))
    }
}
