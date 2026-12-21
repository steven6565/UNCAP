using Uncap.Desktop.Models;
using Xunit;

namespace Uncap.Tests;

public class TabModelsTests
{
    [Fact]
    public void CountdownParserExtractsSeconds()
    {
        Assert.Equal(10, CountdownParser.ExtractSeconds("Please wait 10 seconds"));
        Assert.Equal(5, CountdownParser.ExtractSeconds("Ready in 5s"));
        Assert.Equal(0, CountdownParser.ExtractSeconds("0 sec left"));
        Assert.Null(CountdownParser.ExtractSeconds("No timer here"));
        Assert.Null(CountdownParser.ExtractSeconds("999 seconds"));
    }

    [Fact]
    public void TabModelsHoldIndependentIdentifiers()
    {
        var t1 = new TabModel { Number = 1 };
        var t2 = new TabModel { Number = 2 };
        Assert.NotEqual(t1.Id, t2.Id);
        Assert.Equal(WorkflowState.Initializing, t1.State);
        Assert.Equal(0, t1.NavigationCount);
        Assert.False(t1.Paused);
    }

    [Fact]
    public void UrlHelperNormalizesValidHttpAndHttpsOnly()
    {
        Assert.Equal("https://example.com/", UrlHelper.Normalize("example.com")?.ToString());
        Assert.Equal("http://127.0.0.1:8080/test", UrlHelper.Normalize("http://127.0.0.1:8080/test")?.ToString());
        Assert.Null(UrlHelper.Normalize("javascript:alert(1)"));
        Assert.Null(UrlHelper.Normalize("   "));
        Assert.Null(UrlHelper.Normalize(null));
    }
}
