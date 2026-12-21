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
        Assert.Null(CountdownParser.ExtractSeconds("No timer here"));
    }

    [Fact]
    public void TabModelsHoldIndependentIdentifiers()
    {
        var t1 = new TabModel { Number = 1 };
        var t2 = new TabModel { Number = 2 };
        Assert.NotEqual(t1.Id, t2.Id);
        Assert.Equal(WorkflowState.Initializing, t1.State);
    }
}
