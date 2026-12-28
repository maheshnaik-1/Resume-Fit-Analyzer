import { useState } from "react";
import {
    BarChart,
    Bar,
    XAxis,
    YAxis,
    Tooltip,
    CartesianGrid,
    ResponsiveContainer,
} from "recharts";
import { useTheme } from "../context/ThemeContext";

function CompanyChart({ history = [], companyStats = null }) {
    const { colors } = useTheme();
    const [metric, setMetric] = useState("count");

    let chartData;
    if (Array.isArray(companyStats) && companyStats.length > 0) {
        chartData = companyStats.map((item) => ({
            company: item.company,
            count: item.count,
            averageScore: item.averageScore,
            highestScore: item.highestScore,
        }));
    } else {
        const companyMap = {};
        history.forEach((item) => {
            if (!item.company) return;
            const cleaned = item.company.trim().replace(/\s+/g, " ");
            if (!cleaned) return;
            const key = cleaned.toLowerCase();
            if (!companyMap[key]) {
                companyMap[key] = {
                    company: cleaned,
                    count: 0,
                    sum: 0,
                    highestScore: 0,
                };
            }
            const score = Number(item.ats_score) || 0;
            companyMap[key].count += 1;
            companyMap[key].sum += score;
            if (score > companyMap[key].highestScore) {
                companyMap[key].highestScore = score;
            }
        });
        chartData = Object.values(companyMap).map((c) => ({
            company: c.company,
            count: c.count,
            averageScore: Number((c.sum / c.count).toFixed(2)),
            highestScore: Number(c.highestScore.toFixed(2)),
        }));
    }

    const sortedData = [...chartData]
        .sort((a, b) => (b[metric] ?? 0) - (a[metric] ?? 0))
        .slice(0, 8);

    const hasData = sortedData.length > 0;
    const isScoreMetric = metric !== "count";

    return (
        <div className="card analytics-card">
            <div className="analytics-card-header">
                <h2>🏢 Company Analysis</h2>
                <div className="analytics-metric-toggle" role="group" aria-label="Company chart metric">
                    <button
                        type="button"
                        className={`analytics-toggle-btn ${metric === "count" ? "active" : ""}`}
                        onClick={() => setMetric("count")}
                    >
                        Count
                    </button>
                    <button
                        type="button"
                        className={`analytics-toggle-btn ${metric === "averageScore" ? "active" : ""}`}
                        onClick={() => setMetric("averageScore")}
                    >
                        Avg ATS
                    </button>
                    <button
                        type="button"
                        className={`analytics-toggle-btn ${metric === "highestScore" ? "active" : ""}`}
                        onClick={() => setMetric("highestScore")}
                    >
                        Best
                    </button>
                </div>
            </div>

            {!hasData ? (
                <div className="analytics-empty">
                    <p>No company analysis history available yet.</p>
                </div>
            ) : (
                <div className="role-scroll">
                    <ResponsiveContainer
                        width="100%"
                        height={Math.max(sortedData.length * 44 + 40, 240)}
                    >
                        <BarChart
                            data={sortedData}
                            layout="vertical"
                            barSize={18}
                            margin={{ top: 10, right: 30, left: 5, bottom: 10 }}
                        >
                            <CartesianGrid
                                stroke={colors.border}
                                strokeDasharray="3 3"
                                horizontal={false}
                            />

                            <XAxis
                                type="number"
                                domain={isScoreMetric ? [0, 100] : [0, "auto"]}
                                allowDecimals={false}
                                tickFormatter={(val) => (isScoreMetric ? `${val}%` : val)}
                                tick={{ fill: colors.textSecondary, fontSize: 12, fontWeight: 500 }}
                                axisLine={{ stroke: colors.border }}
                                tickLine={{ stroke: colors.border }}
                            />

                            <YAxis
                                dataKey="company"
                                type="category"
                                width={115}
                                tick={{ fill: colors.textSecondary, fontSize: 12, fontWeight: 600 }}
                                axisLine={{ stroke: colors.border }}
                                tickLine={{ stroke: colors.border }}
                            />

                            <Tooltip
                                formatter={(value) => {
                                    if (metric === "averageScore") return [`${Number(value).toFixed(2)}%`, "Avg ATS"];
                                    if (metric === "highestScore") return [`${Number(value).toFixed(2)}%`, "Best ATS"];
                                    return [`${value} ${value === 1 ? "analysis" : "analyses"}`, "Total"];
                                }}
                                labelFormatter={(label) => `Company: ${label}`}
                                contentStyle={{
                                    background: colors.surface,
                                    color: colors.text,
                                    border: `1px solid ${colors.border}`,
                                    borderRadius: "12px",
                                    boxShadow: colors.shadow,
                                }}
                                labelStyle={{ color: colors.text, fontWeight: 600 }}
                                itemStyle={{ color: colors.text }}
                                cursor={{ stroke: colors.primary, strokeDasharray: "4 4" }}
                            />

                            <Bar
                                dataKey={metric}
                                fill={colors.primary}
                                radius={[0, 6, 6, 0]}
                                isAnimationActive={false}
                            />
                        </BarChart>
                    </ResponsiveContainer>
                </div>
            )}
        </div>
    );
}

export default CompanyChart;
