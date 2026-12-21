namespace Uncap.Desktop.Models;

public enum WorkflowState
{
    Initializing,
    Loading,
    Analyzing,
    Waiting,
    Ready,
    Running,
    DestinationReached,
    Completed,
    Paused,
    Failed,
    ManualReview
}

public static class CountdownParser
{
    public static int? ExtractSeconds(string? text)
    {
        if (string.IsNullOrWhiteSpace(text)) return null;
        var m = System.Text.RegularExpressions.Regex.Match(
            text,
            @"(\d{1,3})\s*(?:s|sec|secs|second|seconds)\b",
            System.Text.RegularExpressions.RegexOptions.IgnoreCase);
        if (m.Success && int.TryParse(m.Groups[1].Value, out var secs) && secs is >= 0 and <= 600)
            return secs;
        return null;
    }
}

public static class UrlHelper
{
    public static Uri? Normalize(string? raw)
    {
        if (string.IsNullOrWhiteSpace(raw)) return null;
        var trimmed = raw.Trim();
        if (!trimmed.StartsWith("http://", StringComparison.OrdinalIgnoreCase) &&
            !trimmed.StartsWith("https://", StringComparison.OrdinalIgnoreCase))
        {
            trimmed = "https://" + trimmed;
        }
        return Uri.TryCreate(trimmed, UriKind.Absolute, out var uri) &&
               (uri.Scheme == Uri.UriSchemeHttp || uri.Scheme == Uri.UriSchemeHttps)
            ? uri
            : null;
    }
}

public sealed class TabModel
{
    public string Id { get; init; } = Guid.NewGuid().ToString("N")[..8];
    public int Number { get; init; }
    public string Title { get; set; } = "New Tab";
    public string Url { get; set; } = "https://example.com";
    public WorkflowState State { get; set; } = WorkflowState.Initializing;
    public int NavigationCount { get; set; }
    public bool Paused { get; set; }
    public DateTime CreatedAt { get; init; } = DateTime.UtcNow;
}

public sealed record HistoryEntry(DateTime TimestampUtc, int TabNumber, string Url, string State);
